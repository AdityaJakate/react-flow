package com.eqomply.rbisimplify.obligation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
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

import java.sql.Date;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.function.BiConsumer;

/**
 * At startup, after the seed pack: reads a due rule for every obligation that has none yet, and checks every
 * unchecked quote against the stored text of the paragraphs it cites. A quote that the stored text does not contain
 * is removed (it is not RBI's words); one whose paragraphs are not stored yet is kept, hidden, and checked again
 * next time. Safe to run again: done rows are skipped.
 */
@Component
@Order(20)
public class TrustBackfill implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(TrustBackfill.class);
    static final int BATCH = 1000;
    private static final TypeReference<List<String>> STRINGS = new TypeReference<>() {};

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private final Clock clock;
    @Value("${app.trust.backfill-enabled:true}") boolean enabled = true;
    private volatile Report lastRun;

    public TrustBackfill(JdbcTemplate jdbc, TransactionTemplate tx, ObjectMapper json, Clock clock) {
        this.jdbc = jdbc; this.tx = tx; this.json = json; this.clock = clock;
    }

    /** What one run did. {@code nulledCodes} lists up to 50 obligations whose quote was removed. */
    public record Report(Instant ranAt, Map<String, Integer> dueRulesRead, int quotesVerified, int quotesRemoved,
                         int quotesWaitingForText, List<String> nulledCodes) {}

    @Override
    public void run(ApplicationArguments args) {
        if (enabled) runNow();
    }

    /** Again each morning, after the night's RBI import may have stored the text that unchecked quotes wait for. */
    @Scheduled(cron = "${app.trust.cron:0 0 5 * * *}", zone = "Asia/Kolkata")
    public void scheduled() {
        if (enabled) runNow();
    }

    public Optional<Report> lastRun() { return Optional.ofNullable(lastRun); }

    public synchronized Report runNow() {
        Map<String, Integer> due = readDueRules();
        QuoteCounts q = verifyQuotes();
        Report r = new Report(clock.instant(), due, q.verified, q.removed, q.waiting, q.removedCodes);
        log.info("Trust backfill: due rules read {}, quotes verified {}, removed {}, waiting for RBI's text {}",
                due, q.verified, q.removed, q.waiting);
        lastRun = r;
        return r;
    }

    // ---- due rules ------------------------------------------------------------------------------------------------

    private record DueRow(long id, String steps, String title, String plain, String para, Date dueOn, String source) {}

    Map<String, Integer> readDueRules() {
        Map<String, Integer> counts = new TreeMap<>();
        while (true) {
            List<DueRow> rows = jdbc.query("select id, steps::text, title, plain, para, due_on, source from obligation "
                    + "where due_kind is null order by id limit " + BATCH, (rs, i) -> new DueRow(rs.getLong(1), rs.getString(2),
                    rs.getString(3), rs.getString(4), rs.getString(5), rs.getDate(6), rs.getString(7)));
            if (rows.isEmpty()) return counts;
            List<Object[]> updates = new ArrayList<>();
            for (DueRow row : rows) {
                DueRuleParser.DueStep step = DueRuleParser.takeDueStep(strings(row.steps()));
                DueRule rule = Obligation.SOURCE_EDITOR.equals(row.source()) && row.dueOn() != null
                        ? DueRuleParser.fixed(row.dueOn().toLocalDate(), step.dueText(), row.para())
                        : DueRuleParser.parse(step.dueText(), row.title(), row.plain(), row.para());
                counts.merge(rule.kind().dbValue(), 1, Integer::sum);
                updates.add(new Object[]{rule.kind().dbValue(), rule.frequency() == null ? null : rule.frequency().dbValue(),
                        rule.withinDays(), rule.event(), rule.text(), rule.para(), sqlDate(rule.effectiveFrom()), rule.referenceDate(),
                        sqlDate(rule.dueOn()), toJson(step.otherSteps()), row.id()});
            }
            tx.executeWithoutResult(s -> jdbc.batchUpdate("""
                    update obligation set due_kind = ?, due_frequency = ?, due_within_days = ?, due_event = ?, due_text = ?,
                           due_para = ?, effective_from = ?, reference_date = ?, due_on = ?, steps = ?::jsonb where id = ?""",
                    updates, new int[]{Types.VARCHAR, Types.VARCHAR, Types.INTEGER, Types.VARCHAR, Types.VARCHAR, Types.VARCHAR,
                            Types.DATE, Types.VARCHAR, Types.DATE, Types.VARCHAR, Types.BIGINT}));
        }
    }

    // ---- quotes ---------------------------------------------------------------------------------------------------

    private static final class QuoteCounts {
        int verified, removed, waiting;
        final List<String> removedCodes = new ArrayList<>();
    }

    private record QuoteRow(long id, String code, String para, String quote) {}

    QuoteCounts verifyQuotes() {
        QuoteCounts counts = new QuoteCounts();
        scanQuotes("not quote_verified", (row, result) -> {
            switch (result) {
                case VERIFIED -> {
                    jdbc.update("update obligation set quote_verified = true where id = ?", row.id());
                    counts.verified++;
                }
                case NOT_FOUND -> {
                    jdbc.update("update obligation set quote = null, quote_verified = false where id = ?", row.id());
                    counts.removed++;
                    if (counts.removedCodes.size() < 50) counts.removedCodes.add(row.code());
                }
                case NO_SOURCE, NO_QUOTE -> counts.waiting++;
            }
        });
        return counts;
    }

    /**
     * The build gate: codes of obligations whose stored quote the stored text of its cited paragraphs does not
     * contain. Reads only. Must be empty after a backfill.
     */
    public List<String> quotesNotInText() {
        List<String> failing = new ArrayList<>();
        scanQuotes("true", (row, result) -> { if (result == QuoteVerifier.Result.NOT_FOUND) failing.add(row.code()); });
        return failing;
    }

    /**
     * Checks each stored quote matching {@code where} against the text of the paragraphs it cites, one document at a
     * time and each document in one transaction. Documents with no stored text at all are reported as NO_SOURCE
     * without being read.
     */
    private void scanQuotes(String where, BiConsumer<QuoteRow, QuoteVerifier.Result> onResult) {
        Set<Long> sourced = new HashSet<>(jdbc.queryForList(
                "select distinct document_id from paragraph union select id from document where coalesce(btrim(preamble), '') <> ''", Long.class));
        Map<Long, List<Long>> changes = new HashMap<>();
        jdbc.query("select from_doc_id, to_doc_id from document_link where relation = 'Changes'",
                rs -> { changes.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>()).add(rs.getLong(2)); });
        List<Long> docs = jdbc.queryForList(
                "select distinct document_id from obligation where quote is not null and " + where + " order by 1", Long.class);
        Map<Long, ParagraphIndex> indexes = new HashMap<>();
        for (Long doc : docs) {
            List<Long> withText = new ArrayList<>();
            if (sourced.contains(doc)) withText.add(doc);
            for (Long t : changes.getOrDefault(doc, List.of())) if (sourced.contains(t)) withText.add(t);
            List<QuoteRow> rows = jdbc.query("select id, code, para, quote from obligation where document_id = ? and quote is not null and "
                    + where, (rs, i) -> new QuoteRow(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4)), doc);
            List<ParagraphIndex> texts = withText.stream().map(id -> indexes.computeIfAbsent(id, this::index)).toList();
            tx.executeWithoutResult(s -> rows.forEach(row -> onResult.accept(row, QuoteVerifier.verify(row.quote(), sourcesFor(row, texts)))));
        }
    }

    /** The document's own paragraphs first; the documents it amends only when its own don't hold the citation. */
    private static List<String> sourcesFor(QuoteRow row, List<ParagraphIndex> texts) {
        for (ParagraphIndex index : texts) {
            List<String> sources = index.sourcesFor(row.para());
            if (!sources.isEmpty()) return sources;
        }
        return List.of();
    }

    private ParagraphIndex index(long documentId) {
        List<ParagraphIndex.Para> paras = jdbc.query("""
                select p.no, c.code, c.name, p.body from paragraph p join chapter c on c.id = p.chapter_id
                 where p.document_id = ? order by c.sort_order, p.sort_order""",
                (rs, i) -> new ParagraphIndex.Para(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)), documentId);
        String preamble = jdbc.queryForObject("select preamble from document where id = ?", String.class, documentId);
        return new ParagraphIndex(paras, preamble);
    }

    private List<String> strings(String jsonArray) {
        try { return jsonArray == null ? List.of() : json.readValue(jsonArray, STRINGS); }
        catch (JsonProcessingException e) { return List.of(); }
    }

    private String toJson(List<String> steps) {
        try { return json.writeValueAsString(steps); }
        catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }

    private static Date sqlDate(java.time.LocalDate d) { return d == null ? null : Date.valueOf(d); }
}
