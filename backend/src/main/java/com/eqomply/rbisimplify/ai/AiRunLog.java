package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.eqomply.rbisimplify.obligation.DutyClassification;
import com.eqomply.rbisimplify.obligation.DutyClassifier;
import com.eqomply.rbisimplify.obligation.QuoteAnchor;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.*;

/**
 * The record of every AI reading of a document (table ai_run): which provider, model and prompt version read which
 * input, what came back and what was kept. The simplify job reads it to skip a document whose text and prompt are the
 * same as at its last good reading, and to keep a month's AI use within {@code app.ai.monthly-token-budget}.
 */
@Component
public class AiRunLog {
    static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    public static final String BUDGET_REACHED = "monthly AI budget reached";

    /** A log that keeps nothing: for unit tests that build the simplify service by hand. */
    static final AiRunLog NONE = new AiRunLog(null, Clock.systemUTC());

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();

    public AiRunLog(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc; this.clock = clock;
    }

    /** The job of one call of a document read chapter by chapter ({@link ChapterReading}); its parent row is the document's. */
    public static final String CHAPTER_JOB = "ai-simplify-chapter";

    /**
     * One run as it is written. {@code answer} only for shadow runs (the AI's whole reading, to promote later).
     * {@code chunk}: the part's label, for one call of a document read in parts; {@code capHit}: that call (or a
     * document read in one call) gave as many duties as the limit; {@code parentRunId}: the document's row of a call.
     */
    public record Row(long documentId, String job, String provider, String model, String promptVersion, String inputSha,
                      Instant startedAt, Instant finishedAt, String outcome, long inputTokens, long outputTokens,
                      Integer dutiesReturned, Integer dutiesKept, Map<String, Integer> dutiesDropped, String stoppedEarly,
                      String error, boolean shadow, JsonNode answer, String chunk, boolean capHit, Long parentRunId) {
        /** A row of a whole reading, not a part. */
        public Row(long documentId, String job, String provider, String model, String promptVersion, String inputSha,
                   Instant startedAt, Instant finishedAt, String outcome, long inputTokens, long outputTokens,
                   Integer dutiesReturned, Integer dutiesKept, Map<String, Integer> dutiesDropped, String stoppedEarly,
                   String error, boolean shadow, JsonNode answer) {
            this(documentId, job, provider, model, promptVersion, inputSha, startedAt, finishedAt, outcome, inputTokens, outputTokens,
                    dutiesReturned, dutiesKept, dutiesDropped, stoppedEarly, error, shadow, answer, null, false, null);
        }

        /** The same row as one call of the document row {@code parent}. */
        public Row childOf(long parent) {
            return new Row(documentId, CHAPTER_JOB, provider, model, promptVersion, inputSha, startedAt, finishedAt, outcome, inputTokens,
                    outputTokens, dutiesReturned, dutiesKept, dutiesDropped, stoppedEarly, error, shadow, null, chunk, capHit, parent);
        }
    }

    /**
     * One run as GET /api/admin/documents/{code}/ai-runs shows it, newest first. {@code dutiesDroppedReasons}: reason
     * to count. {@code promotedAt} / {@code discardedAt}: what an editor did with a shadow run.
     */
    public record View(long id, String job, String provider, String model, String promptVersion, String inputSha,
                       Instant startedAt, Instant finishedAt, String outcome, long inputTokens, long outputTokens,
                       Integer dutiesReturned, Integer dutiesKept, Map<String, Integer> dutiesDroppedReasons, boolean shadow,
                       String stoppedEarly, String error, Instant promotedAt, String promotedBy, Instant discardedAt,
                       String discardedBy, String chunk, boolean capHit, Long parentRunId) {}

    /** The input and prompt of a document's last good live reading. */
    public record Last(String inputSha, String promptVersion) {}

    public boolean keeps() { return jdbc != null; }

    /** Writes one run and returns its id (0 when nothing is kept). */
    public long record(Row r) {
        if (jdbc == null) return 0;
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(c -> {
            PreparedStatement ps = c.prepareStatement("""
                    insert into ai_run (document_id, job, provider, model, prompt_version, input_sha, started_at, finished_at,
                                        outcome, input_tokens, output_tokens, duties_returned, duties_kept, duties_dropped_reasons,
                                        stopped_early, error, shadow, answer, chunk, cap_hit, parent_run_id)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?::jsonb, ?, ?, ?)""", Statement.RETURN_GENERATED_KEYS);
            int i = 1;
            ps.setLong(i++, r.documentId());
            ps.setString(i++, cut(r.job(), 40));
            ps.setString(i++, cut(r.provider(), 40));
            ps.setString(i++, cut(r.model(), 60));
            ps.setString(i++, r.promptVersion());
            ps.setString(i++, r.inputSha());
            ps.setTimestamp(i++, Timestamp.from(r.startedAt()));
            ps.setTimestamp(i++, r.finishedAt() == null ? null : Timestamp.from(r.finishedAt()));
            ps.setString(i++, cut(r.outcome(), 40));
            ps.setLong(i++, r.inputTokens());
            ps.setLong(i++, r.outputTokens());
            ps.setObject(i++, r.dutiesReturned());
            ps.setObject(i++, r.dutiesKept());
            ps.setString(i++, write(r.dutiesDropped() == null ? Map.of() : new TreeMap<>(r.dutiesDropped())));
            ps.setString(i++, cut(r.stoppedEarly(), 200));
            ps.setString(i++, cut(r.error(), 300));
            ps.setBoolean(i++, r.shadow());
            ps.setString(i++, r.answer() == null ? null : write(r.answer()));
            ps.setString(i++, cut(r.chunk(), 200));
            ps.setBoolean(i++, r.capHit());
            ps.setObject(i, r.parentRunId());
            return ps;
        }, keys);
        Map<String, Object> k = keys.getKeys();
        Object id = k == null ? null : k.get("id");
        return id instanceof Number n ? n.longValue() : 0;
    }

    /**
     * The document's last good live reading: outcome Done, not a shadow run unless an editor promoted it. Empty when
     * there is none or nothing is kept.
     */
    public Optional<Last> lastDone(long documentId) {
        if (jdbc == null) return Optional.empty();
        return jdbc.query("""
                select input_sha, prompt_version from ai_run
                 where document_id = ? and job = 'ai-simplify' and outcome = 'Done' and (not shadow or promoted_at is not null)
                 order by coalesce(promoted_at, finished_at, started_at) desc, id desc limit 1""",
                (rs, n) -> new Last(rs.getString(1), rs.getString(2)), documentId).stream().findFirst();
    }

    /** Tokens in and out of every AI run since the start of this calendar month, India time (a chapter call counted once). */
    public long tokensThisMonth() {
        if (jdbc == null) return 0;
        Instant from = ZonedDateTime.now(clock.withZone(INDIA)).withDayOfMonth(1).toLocalDate().atStartOfDay(INDIA).toInstant();
        // A chapter call's tokens are in its document's row too.
        Long used = jdbc.queryForObject("select coalesce(sum(input_tokens + output_tokens), 0) from ai_run where started_at >= ? and job <> ?",
                Long.class, Timestamp.from(from), CHAPTER_JOB);
        return used == null ? 0 : used;
    }

    /** True when {@code budget} is set (above 0) and this month's runs have used it up. */
    public boolean budgetReached(long budget) {
        return budgetReached(budget, 0);
    }

    /** {@link #budgetReached(long)}, counting {@code pending} tokens already spent but not yet recorded (earlier parts of the document being read). */
    public boolean budgetReached(long budget, long pending) {
        return budget > 0 && tokensThisMonth() + pending >= budget;
    }

    /**
     * Documents for a shadow run when none are named: ones the AI has read (Done) whose last good reading used another
     * prompt version or has no record, newest first.
     */
    public List<Long> idsForShadow(int limit) {
        if (jdbc == null) return List.of();
        return jdbc.queryForList("""
                select d.id from document d
                 where d.text_status = 'Loaded' and d.ai_status = 'Done'
                   and coalesce((select r.prompt_version from ai_run r
                                  where r.document_id = d.id and r.job = 'ai-simplify' and r.outcome = 'Done' and (not r.shadow or r.promoted_at is not null)
                                  order by coalesce(r.promoted_at, r.finished_at, r.started_at) desc, r.id desc limit 1), '') <> ?
                 order by d.issued_on desc nulls last, d.id limit ?""", Long.class, AiSimplifyService.PROMPT_VERSION, limit);
    }

    /**
     * Codes of documents whose last good live reading hit the duty limit: a call of a document read in parts, or the
     * document's one call, gave as many duties as the limit. Documents with no recorded reading are not listed.
     */
    public List<String> documentsCapHit() {
        if (jdbc == null) return List.of();
        return jdbc.queryForList("""
                with last as (
                  select distinct on (r.document_id) r.id, r.document_id, r.cap_hit
                    from ai_run r
                   where r.job = 'ai-simplify' and r.outcome = 'Done' and (not r.shadow or r.promoted_at is not null)
                   order by r.document_id, coalesce(r.promoted_at, r.finished_at, r.started_at) desc, r.id desc)
                select d.code from last join document d on d.id = last.document_id
                 where last.cap_hit or exists (select 1 from ai_run c where c.parent_run_id = last.id and c.cap_hit)
                 order by d.code""", String.class);
    }

    /** Ids of documents with a recorded good live reading. */
    public Set<Long> documentsWithReading() {
        if (jdbc == null) return Set.of();
        return new HashSet<>(jdbc.queryForList("""
                select distinct document_id from ai_run
                 where job = 'ai-simplify' and outcome = 'Done' and (not shadow or promoted_at is not null)""", Long.class));
    }

    /** The document's runs, newest first, at most {@code limit}. */
    public List<View> forDocument(long documentId, int limit) {
        if (jdbc == null) return List.of();
        return jdbc.query("""
                select id, job, provider, model, prompt_version, input_sha, started_at, finished_at, outcome, input_tokens,
                       output_tokens, duties_returned, duties_kept, duties_dropped_reasons::text, shadow, stopped_early, error,
                       promoted_at, promoted_by, discarded_at, discarded_by, chunk, cap_hit, parent_run_id
                  from ai_run where document_id = ? order by started_at desc, id desc limit ?""", this::view, documentId, limit);
    }

    /**
     * A duty a shadow run found, as obligation_candidate keeps it. {@code dutyType} and {@code functions} are as the
     * register would sort them (the AI's own when it gave known values, else our rules).
     */
    public record Candidate(long id, long aiRunId, int position, String title, String plain, String para, String quote,
                            String dueText, String dutyType, List<String> functions, String address, Integer quoteStart,
                            Integer quoteEnd, String quotePara, String quoteSourceSha, String quoteAnchor) {}

    /** A shadow run whose candidates are waiting for an editor. */
    public record PendingShadow(long id, Instant ranAt, String provider, String model, String promptVersion, String inputSha,
                                JsonNode answer) {}

    /**
     * Writes a shadow run's duties for the document, in place of any it had waiting from an earlier shadow run (that
     * run is marked discarded, by "a newer shadow run").
     */
    public void replaceCandidates(long documentId, long runId, List<AiObligationSync.Duty> duties) {
        if (jdbc == null) return;
        jdbc.update("""
                update ai_run set discarded_at = ?, discarded_by = 'a newer shadow run'
                 where document_id = ? and shadow and id <> ? and promoted_at is null and discarded_at is null""",
                Timestamp.from(clock.instant()), documentId, runId);
        jdbc.update("delete from obligation_candidate where document_id = ? and ai_run_id <> ?", documentId, runId);
        int position = 0;
        for (AiObligationSync.Duty d : duties) {
            position++;
            DutyClassification sorted = DutyClassifier.sortAiDuty(d.dutyType(), d.functions(), d.title(), d.plain(),
                    d.anchor() != null && d.anchor().outcome() == QuoteAnchor.Outcome.PARAGRAPH ? d.quote() : null).classification();
            QuoteAnchor.Anchor a = d.anchor();
            boolean inParagraph = a != null && a.outcome() == QuoteAnchor.Outcome.PARAGRAPH;
            jdbc.update("""
                    insert into obligation_candidate (ai_run_id, document_id, position, title, plain, para, quote, due_text, duty_type,
                                                      functions, address, quote_start, quote_end, quote_para, quote_source_sha, quote_anchor)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?)""",
                    runId, documentId, position, cut(d.title(), 400), d.plain(), cut(d.para(), 60), d.quote(), d.dueText(),
                    sorted.type().dbValue(), write(sorted.functionValues()), a == null ? null : cut(a.address(), 80),
                    a == null || a.span() == null ? null : a.span().start(), a == null || a.span() == null ? null : a.span().end(),
                    a == null ? null : cut(a.quotePara(), 60), a == null ? null : a.sha(),
                    a == null ? null : inParagraph ? "paragraph" : "stored_quote");
        }
    }

    /** The document's shadow run still waiting for an editor, if any (the newest). */
    public Optional<PendingShadow> pendingShadow(long documentId) {
        if (jdbc == null) return Optional.empty();
        return jdbc.query("""
                select id, started_at, provider, model, prompt_version, input_sha, answer::text from ai_run
                 where document_id = ? and shadow and outcome = 'Done' and promoted_at is null and discarded_at is null
                 order by started_at desc, id desc limit 1""",
                (rs, n) -> new PendingShadow(rs.getLong(1), instant(rs, "started_at"), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getString(6), tree(rs.getString(7))), documentId).stream().findFirst();
    }

    /** A shadow run's candidates, in the order the AI gave them. */
    public List<Candidate> candidates(long runId) {
        if (jdbc == null) return List.of();
        return jdbc.query("""
                select id, ai_run_id, position, title, plain, para, quote, due_text, duty_type, functions::text, address, quote_start,
                       quote_end, quote_para, quote_source_sha, quote_anchor
                  from obligation_candidate where ai_run_id = ? order by position, id""",
                (rs, n) -> new Candidate(rs.getLong(1), rs.getLong(2), rs.getInt(3), rs.getString(4), rs.getString(5), rs.getString(6),
                        rs.getString(7), rs.getString(8), rs.getString(9), strings(rs.getString(10)), rs.getString(11),
                        (Integer) rs.getObject(12), (Integer) rs.getObject(13), rs.getString(14), rs.getString(15), rs.getString(16)),
                runId);
    }

    /** Marks a shadow run promoted or discarded and deletes its candidates. */
    public void close(long runId, boolean promoted, String by) {
        if (jdbc == null) return;
        jdbc.update(promoted ? "update ai_run set promoted_at = ?, promoted_by = ? where id = ?"
                        : "update ai_run set discarded_at = ?, discarded_by = ? where id = ?",
                Timestamp.from(clock.instant()), cut(by, 100), runId);
        jdbc.update("delete from obligation_candidate where ai_run_id = ?", runId);
    }

    private JsonNode tree(String text) {
        if (text == null) return null;
        try {
            return json.readTree(text);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private List<String> strings(String text) {
        if (text == null || text.isBlank()) return List.of();
        try {
            return json.readValue(text, new TypeReference<List<String>>() {});
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    private View view(ResultSet rs, int n) throws SQLException {
        return new View(rs.getLong("id"), rs.getString("job"), rs.getString("provider"), rs.getString("model"),
                rs.getString("prompt_version"), rs.getString("input_sha"), instant(rs, "started_at"), instant(rs, "finished_at"),
                rs.getString("outcome"), rs.getLong("input_tokens"), rs.getLong("output_tokens"),
                (Integer) rs.getObject("duties_returned"), (Integer) rs.getObject("duties_kept"),
                reasons(rs.getString("duties_dropped_reasons")), rs.getBoolean("shadow"), rs.getString("stopped_early"),
                rs.getString("error"), instant(rs, "promoted_at"), rs.getString("promoted_by"), instant(rs, "discarded_at"),
                rs.getString("discarded_by"), rs.getString("chunk"), rs.getBoolean("cap_hit"), (Long) rs.getObject("parent_run_id"));
    }

    static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp t = rs.getTimestamp(column);
        return t == null ? null : t.toInstant();
    }

    private Map<String, Integer> reasons(String text) {
        if (text == null || text.isBlank()) return Map.of();
        try {
            return json.readValue(text, new TypeReference<LinkedHashMap<String, Integer>>() {});
        } catch (JsonProcessingException e) {
            return Map.of();
        }
    }

    private String write(Object o) {
        try {
            return json.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    /** What the admin's How it works page says about the run record and the budget. Keep it true when the rules change. */
    @Component
    @Order(31)
    public static final class Description extends PartDescription {
        public Description() {
            super("ai-run-record", "The record of each AI reading, and the monthly AI budget",
                    "Simplify with AI, for every document it reads or decides not to read.",
                    List.of(
                            "Each reading of a document is recorded: the provider, model and prompt version, a fingerprint (SHA-256) of the text exactly as the AI was sent it, the tokens used, how many duties came back, how many were kept and why the others were dropped.",
                            "A document whose text fingerprint and prompt version are the same as at its last good reading is not sent again. The run records it as Unchanged and spends nothing.",
                            "When app.ai.monthly-token-budget is above 0 and this calendar month's readings (India time) have used that many tokens, the run stops before the next document and says \"monthly AI budget reached\".",
                            "A document read chapter by chapter has one row for the document, with the totals, and one row per call, named by its part, with the duties that call gave and whether it reached the limit of 25. Only the document's row counts toward the budget.",
                            "Each document page lists its readings, newest first."),
                    List.of(
                            "The budget is checked before each call: a document read in parts counts the tokens its earlier parts used. The call that crosses it is finished, so the month can end a little over the budget; a document whose parts the budget stops is stored not at all.",
                            "Only the simplify job's readings are recorded and counted. The due and duty type pass is not.",
                            "A new prompt version or a new model alone does not make a document be read again: only documents the AI hasn't read, or failed on, are sent."));
        }
    }
}
