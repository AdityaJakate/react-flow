package com.eqomply.rbisimplify.obligation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.util.*;

/**
 * At startup, after the trust backfill: sorts every obligation that has no duty type yet with {@link DutyClassifier}
 * (classified by "rules"), and recomputes which obligations are on a theme RBI has penalised. Safe to run again:
 * sorted rows are skipped and only changed penalised marks are written. Runs again each morning, after new penalties
 * or AI penalty notes may have come in.
 */
@Component
@Order(21)
public class ClassificationBackfill implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ClassificationBackfill.class);
    /** Each morning, after the trust backfill (app.classification.cron). A placeholder, so the admin's How it works page reads the same schedule. */
    public static final String CRON = "${app.classification.cron:0 15 5 * * *}";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private final Clock clock;
    private final PendingRows rows;
    @Value(TrustBackfill.ENABLED) boolean enabled = true;
    private volatile Report lastRun;

    public ClassificationBackfill(JdbcTemplate jdbc, TransactionTemplate tx, ObjectMapper json, Clock clock) {
        this.jdbc = jdbc; this.tx = tx; this.json = json; this.clock = clock;
        this.rows = new PendingRows(jdbc, tx);
    }

    /** What one run did: rows sorted by our rules, by duty type, and penalised marks set and cleared. */
    public record Report(Instant ranAt, int classified, Map<String, Integer> dutyTypes, int penalisedSet, int penalisedCleared) {}

    @Override
    public void run(ApplicationArguments args) {
        if (enabled) runNow();
    }

    @Scheduled(cron = CRON, zone = "Asia/Kolkata")
    public void scheduled() {
        if (enabled) runNow();
    }

    public Optional<Report> lastRun() { return Optional.ofNullable(lastRun); }

    public synchronized Report runNow() {
        Map<String, Integer> types = new TreeMap<>();
        int classified = classifyPending(types);
        PenalisedCounts penalised = refreshPenalisedThemes();
        Report r = new Report(clock.instant(), classified, types, penalised.set(), penalised.cleared());
        log.info("Classification backfill: {} sorted by rules {}, penalised themes set {}, cleared {}",
                classified, types, penalised.set(), penalised.cleared());
        lastRun = r;
        return r;
    }

    // ---- duty types -------------------------------------------------------------------------------------------------

    private record TextRow(long id, String title, String plain, String verifiedQuote) {}

    int classifyPending(Map<String, Integer> counts) {
        return rows.process("id, title, plain, case when quote_verified then quote end", "classified_by is null",
                (rs, i) -> new TextRow(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4)), TextRow::id,
                "update obligation set duty_type = ?, functions = ?::jsonb, classified_by = ? where id = ?",
                new int[]{Types.VARCHAR, Types.VARCHAR, Types.VARCHAR, Types.BIGINT},
                row -> {
                    DutyClassification c = DutyClassifier.classify(row.title(), row.plain(), row.verifiedQuote());
                    counts.merge(c.type().dbValue(), 1, Integer::sum);
                    return new Object[]{c.type().dbValue(), toJson(c.functionValues()), ClassifiedBy.RULES.dbValue(), row.id()};
                });
    }

    // ---- penalised themes -------------------------------------------------------------------------------------------

    private record Mark(long id, long documentId, String para, boolean penalised) {}

    /** How many penalised marks were set and cleared. */
    public record PenalisedCounts(int set, int cleared) {}

    /** Recomputes every obligation's penalised mark from the penalties and penalty notes now stored. */
    public synchronized PenalisedCounts refreshPenalisedThemes() {
        Map<Long, PenalisedTheme> themes = penalisedThemesByDocument();
        List<Object[]> updates = new ArrayList<>();
        int set = 0, cleared = 0;
        for (Mark m : jdbc.query("select id, document_id, para, penalised_theme from obligation",
                (rs, i) -> new Mark(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getBoolean(4)))) {
            PenalisedTheme theme = themes.get(m.documentId());
            boolean now = theme != null && theme.covers(m.para());
            if (now == m.penalised()) continue;
            updates.add(new Object[]{now, m.id()});
            if (now) set++; else cleared++;
        }
        if (!updates.isEmpty())
            tx.executeWithoutResult(s -> jdbc.batchUpdate("update obligation set penalised_theme = ? where id = ?", updates,
                    new int[]{Types.BOOLEAN, Types.BIGINT}));
        return new PenalisedCounts(set, cleared);
    }

    private Map<Long, PenalisedTheme> penalisedThemesByDocument() {
        Map<Long, PenalisedTheme> out = new HashMap<>();
        jdbc.query("select document_id, para from penalty where document_id is not null",
                rs -> { out.computeIfAbsent(rs.getLong(1), k -> new PenalisedTheme()).penalty(rs.getString(2)); });
        jdbc.query("select id, ai_penalties::text from document where jsonb_typeof(ai_penalties) = 'array' "
                        + "and jsonb_array_length(ai_penalties) > 0",
                rs -> {
                    PenalisedTheme theme = out.computeIfAbsent(rs.getLong(1), k -> new PenalisedTheme());
                    for (JsonNode n : read(rs.getString(2))) {
                        List<String> paras = new ArrayList<>();
                        n.path("paras").forEach(p -> paras.add(p.asText()));
                        theme.note(paras);
                    }
                });
        return out;
    }

    private JsonNode read(String text) {
        try { return json.readTree(text); }
        catch (JsonProcessingException e) { return json.createArrayNode(); }
    }

    private String toJson(List<String> values) {
        try { return json.writeValueAsString(values); }
        catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }
}
