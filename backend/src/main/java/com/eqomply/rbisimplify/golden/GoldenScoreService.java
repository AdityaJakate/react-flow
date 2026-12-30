package com.eqomply.rbisimplify.golden;

import com.eqomply.rbisimplify.obligation.Obligation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.*;

/**
 * Scores the register's live duties of the hand-checked documents ({@link GoldenScorer}) and keeps each score in
 * golden_run, whole, as the admin's Accuracy page reads it.
 */
@Service
public class GoldenScoreService {
    private final GoldenSet set;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    public GoldenScoreService(GoldenSet set, JdbcTemplate jdbc, Clock clock) {
        this.set = set; this.jdbc = jdbc; this.clock = clock;
    }

    /** A score as kept: when it ran, the scorer's result, and the run's id in golden_run (0 when not kept). */
    public record Run(long id, Instant ranAt, GoldenScorer.Result result) {}

    /** Scores the register now, without keeping the result. */
    public GoldenScorer.Result scoreNow() {
        List<GoldenFile> files = set.files();
        List<String> codes = files.stream().map(GoldenFile::document).toList();
        return GoldenScorer.score(files, titles(codes), register(codes));
    }

    /** Scores the register now and keeps the result in golden_run. */
    public Run scoreAndKeep(String by) {
        GoldenScorer.Result r = scoreNow();
        Instant at = clock.instant();
        ObjectNode body = toJson(at, r);
        Long id = jdbc.queryForObject("insert into golden_run (ran_at, ran_by, golden_files, result) values (?, ?, ?, ?::jsonb) returning id",
                Long.class, Timestamp.from(at), by, r.goldenFiles(), write(body));
        return new Run(id == null ? 0 : id, at, r);
    }

    /**
     * A result as the Accuracy page reads it: {@code ranAt}, {@code overall}, {@code documents} (each with {@code code},
     * {@code goldDuties}, {@code storedDuties}, {@code matched}, {@code complete}, {@code scores}) and {@code labelledBy},
     * plus the counts behind each score.
     */
    public ObjectNode toJson(Instant ranAt, GoldenScorer.Result r) {
        ObjectNode n = json.valueToTree(r);
        n.put("ranAt", ranAt.toString());
        return n;
    }

    /** The newest kept score, as {@link #toJson} wrote it, or empty before the first. */
    public Optional<JsonNode> latest() {
        return jdbc.query("select result::text from golden_run order by ran_at desc, id desc limit 1", (rs, i) -> read(rs.getString(1)))
                .stream().filter(Objects::nonNull).findFirst();
    }

    /** How many hand-check files load, and whether any says an AI labelled it. */
    public record SetInfo(int files, boolean labelledByAi) {}

    public SetInfo setInfo() {
        List<GoldenFile> files = set.files();
        boolean ai = files.stream().anyMatch(f -> f.labelledBy() != null && GoldenScorer.saysAi(f.labelledBy()));
        return new SetInfo(files.size(), ai);
    }

    private Map<String, String> titles(List<String> codes) {
        Map<String, String> out = new LinkedHashMap<>();
        if (codes.isEmpty()) return out;
        new NamedParameterJdbcTemplate(jdbc).query("select code, title from document where code in (:codes) order by code",
                new MapSqlParameterSource("codes", codes), rs -> { out.put(rs.getString(1), rs.getString(2)); });
        return out;
    }

    /** The live duties of these documents, in the register's order; our own mappings (not RBI's duties) left out. */
    private Map<String, List<GoldenScorer.StoredDuty>> register(List<String> codes) {
        Map<String, List<GoldenScorer.StoredDuty>> out = new LinkedHashMap<>();
        if (codes.isEmpty()) return out;
        new NamedParameterJdbcTemplate(jdbc).query("""
                select d.code doc, o.code, o.para, o.title, o.plain, o.quote, o.quote_start, o.quote_end, o.quote_anchor,
                       o.quote_source_sha, o.due_text, o.ai_check, o.clause_label,
                       (o.check_sentence_found is false or o.check_facts_match is false or o.check_meaning_kept is false
                        or o.check_due_read is false) rules_flagged
                  from obligation o join document d on d.id = o.document_id
                 where d.code in (:codes) and o.retired_at is null and not o.mapping and o.bearer = 'entity'
                 order by d.code, o.sort_order, o.id""", new MapSqlParameterSource("codes", codes), rs -> {
            Obligation o = new Obligation();
            o.quote = rs.getString("quote");
            o.quoteStart = (Integer) rs.getObject("quote_start");
            o.quoteEnd = (Integer) rs.getObject("quote_end");
            o.quoteAnchor = rs.getString("quote_anchor");
            o.quoteSourceSha = rs.getString("quote_source_sha");
            out.computeIfAbsent(rs.getString("doc"), k -> new ArrayList<>()).add(new GoldenScorer.StoredDuty(rs.getString("code"),
                    rs.getString("para"), rs.getString("title"), rs.getString("plain"), o.quote, o.quoteSentence(), rs.getString("due_text"),
                    rs.getBoolean("rules_flagged"), rs.getString("ai_check"), rs.getString("clause_label")));
        });
        return out;
    }

    private String write(JsonNode n) {
        try {
            return json.writeValueAsString(n);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonNode read(String text) {
        try {
            return text == null ? null : json.readTree(text);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
}
