package com.eqomply.rbisimplify.obligation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.util.*;

/**
 * Works out the automatic checks ({@link ObligationChecks}) again for live AI obligations, a document at a time, from
 * what is stored now: the morning trust check runs it for all of them, and the AI due date pass for the documents it
 * touched. Changes nothing but the checks, whether a placed quote is shown, and the awaiting-re-anchor flag.
 */
@Component
public class ObligationCheckBackfill {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final CitedTextReader citedText;
    private final ObjectMapper json;
    private final Clock clock;

    public ObligationCheckBackfill(JdbcTemplate jdbc, TransactionTemplate tx, CitedTextReader citedText, ObjectMapper json, Clock clock) {
        this.jdbc = jdbc; this.tx = tx; this.citedText = citedText; this.json = json; this.clock = clock;
    }

    /** How many live AI duties were checked, how many passed every check, wait for the re-anchor job, or cite ambiguously. */
    public record Counts(int checked, int autoChecked, int awaitingReanchor, int ambiguous) {}

    /** Every live AI obligation. */
    public Counts recomputeAll() {
        return recompute(null);
    }

    /** The live AI obligations of these documents; null for all. */
    public Counts recompute(Collection<Long> documentIds) {
        Map<Long, List<Obligation>> byDocument = liveAiByDocument();
        if (documentIds != null) byDocument.keySet().retainAll(new HashSet<>(documentIds));
        CitedTextReader.Session texts = citedText.open();
        Instant now = clock.instant();
        int checked = 0, auto = 0, awaiting = 0, ambiguous = 0;
        List<Object[]> args = new ArrayList<>();
        for (var entry : byDocument.entrySet()) {
            CitedText text = texts.of(entry.getKey());
            ParagraphIndex own = texts.own(entry.getKey());
            for (Obligation o : entry.getValue()) {
                Stored before = Stored.of(o);
                ObligationChecks.refresh(o, text, !own.isEmpty(), own.numbersRepeatAcrossChapters(), now);
                // Only what changed is written, so a morning with nothing new writes almost nothing.
                if (!before.equals(Stored.of(o)))
                    args.add(new Object[]{o.quoteVerified, o.awaitingReanchor, o.checkSentenceFound, o.checkFactsMatch, o.checkMeaningKept,
                            o.checkDueRead, toJson(o.checkProblems), Timestamp.from(now), o.id});
                checked++;
                if (o.autoChecked()) auto++;
                if (o.awaitingReanchor) awaiting++;
                if (o.citationAmbiguous) ambiguous++;
            }
            if (args.size() >= BATCH) { write(args); args.clear(); }
        }
        write(args);
        return new Counts(checked, auto, awaiting, ambiguous);
    }

    static final int BATCH = 2000;

    /** The stored values the checks write, to tell whether a row changed. */
    record Stored(boolean quoteVerified, boolean awaitingReanchor, Boolean sentenceFound, Boolean factsMatch, Boolean meaningKept,
                  Boolean dueRead, List<String> problems) {
        static Stored of(Obligation o) {
            return new Stored(o.quoteVerified, o.awaitingReanchor, o.checkSentenceFound, o.checkFactsMatch, o.checkMeaningKept,
                    o.checkDueRead, o.checkProblems == null ? List.of() : List.copyOf(o.checkProblems));
        }
    }

    private void write(List<Object[]> args) {
        if (args.isEmpty()) return;
        tx.executeWithoutResult(s -> jdbc.batchUpdate("""
                update obligation set quote_verified = ?, awaiting_reanchor = ?, check_sentence_found = ?, check_facts_match = ?,
                       check_meaning_kept = ?, check_due_read = ?, check_problems = ?::jsonb, checked_at = ? where id = ?""",
                args, new int[]{Types.BOOLEAN, Types.BOOLEAN, Types.BOOLEAN, Types.BOOLEAN, Types.BOOLEAN, Types.BOOLEAN,
                        Types.VARCHAR, Types.TIMESTAMP, Types.BIGINT}));
    }

    /** Every live AI obligation with the fields the checks read, by document, in one query. */
    Map<Long, List<Obligation>> liveAiByDocument() {
        Map<Long, List<Obligation>> out = new TreeMap<>();
        jdbc.query("""
                select document_id, id, code, para, title, plain, quote, due_text, quote_start, quote_end, quote_para, quote_source_sha, quote_anchor,
                       citation_ambiguous, awaiting_reanchor, quote_verified, address, check_sentence_found, check_facts_match,
                       check_meaning_kept, check_due_read, check_problems::text as problems, clause_label, clause_start, clause_end,
                       locked_fields::text as locked
                  from obligation where source = 'ai' and retired_at is null order by document_id, id""", rs -> {
            Obligation o = new Obligation();
            o.id = rs.getLong("id"); o.code = rs.getString("code"); o.source = Obligation.SOURCE_AI;
            o.para = rs.getString("para"); o.title = rs.getString("title"); o.plain = rs.getString("plain");
            o.quote = rs.getString("quote"); o.dueText = rs.getString("due_text");
            o.quoteStart = (Integer) rs.getObject("quote_start"); o.quoteEnd = (Integer) rs.getObject("quote_end");
            o.quotePara = rs.getString("quote_para"); o.quoteSourceSha = rs.getString("quote_source_sha");
            o.quoteAnchor = rs.getString("quote_anchor"); o.citationAmbiguous = rs.getBoolean("citation_ambiguous");
            o.awaitingReanchor = rs.getBoolean("awaiting_reanchor"); o.quoteVerified = rs.getBoolean("quote_verified");
            o.address = rs.getString("address");
            o.clauseLabel = rs.getString("clause_label");
            o.clauseStart = (Integer) rs.getObject("clause_start"); o.clauseEnd = (Integer) rs.getObject("clause_end");
            o.lockedFields = new ArrayList<>(strings(rs.getString("locked")));
            o.checkSentenceFound = (Boolean) rs.getObject("check_sentence_found");
            o.checkFactsMatch = (Boolean) rs.getObject("check_facts_match");
            o.checkMeaningKept = (Boolean) rs.getObject("check_meaning_kept");
            o.checkDueRead = (Boolean) rs.getObject("check_due_read");
            o.checkProblems = new ArrayList<>(strings(rs.getString("problems")));
            out.computeIfAbsent(rs.getLong("document_id"), k -> new ArrayList<>()).add(o);
        });
        return out;
    }

    private static final com.fasterxml.jackson.core.type.TypeReference<List<String>> STRINGS = new com.fasterxml.jackson.core.type.TypeReference<>() {};

    List<String> strings(String jsonArray) {
        try { return jsonArray == null ? List.of() : json.readValue(jsonArray, STRINGS); }
        catch (JsonProcessingException e) { return List.of(); }
    }

    String toJson(List<String> problems) {
        try { return json.writeValueAsString(problems == null ? List.of() : problems); }
        catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }
}
