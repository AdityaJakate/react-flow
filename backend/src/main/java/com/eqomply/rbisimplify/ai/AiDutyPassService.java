package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.ai.DutyPassRules.Candidate;
import com.eqomply.rbisimplify.ai.DutyPassRules.Header;
import com.eqomply.rbisimplify.ai.DutyPassRules.Verdict;
import com.eqomply.rbisimplify.ai.Simplifier.Reply;
import com.eqomply.rbisimplify.document.DocumentStatusService;
import com.eqomply.rbisimplify.obligation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Date;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A paid AI pass over the register's AI duties that the rules could not settle: those still undated, and those the
 * keyword rules could only sort as "process". One request per document, with the duties and their cited paragraphs.
 * A due wording is kept only when it is found in those paragraphs, and the due rules decide what it means; a sorting
 * is kept only when every value is known. Duties an editor reviewed or sorted are never touched. Each duty asked about
 * is marked, so the next run carries on with the rest; duties whose cited text isn't stored yet wait for it.
 * Run by hand from the admin Jobs page ({@code AiDutyPassJob}).
 */
@Service
public class AiDutyPassService {
    private static final Logger log = LoggerFactory.getLogger(AiDutyPassService.class);
    static final String ACTOR = "ai-duty-pass";
    static final int STOP_AFTER_FAILURES = 5;
    static final String TOO_LONG = "Too long";

    /** The live register's AI duties the pass can still help with. {@link DutyPassRules#candidate} says the same in Java. */
    private static final String CANDIDATES = """
            select o.id, o.code, o.title, o.plain, o.para, o.document_id,
                   o.due_kind = 'undated' as needs_due,
                   coalesce(o.classified_by = 'rules' and o.duty_type = 'process', false) as needs_sort,
                   d.doc_type, d.title as doc_title, d.issued_on
              from obligation o join document d on d.id = o.document_id
             where o.source = 'ai' and o.retired_at is null and o.due_ai_checked_at is null and d.published
               and o.review_state <> 'reviewed' and coalesce(o.classified_by, '') <> 'editor'
               and (o.due_kind = 'undated' or (o.classified_by = 'rules' and o.duty_type = 'process'))
             order by o.document_id, o.sort_order, o.id""";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ObligationRepository obligations;
    private final ObligationChangeLog changeLog;
    private final CitedTextReader citedText;
    private final DocumentStatusService statuses;
    private final Simplifier simplifier;
    private final AiProperties props;
    private final Clock clock;
    private final ObligationCheckBackfill checks;
    private final AtomicBoolean running = new AtomicBoolean();

    public AiDutyPassService(JdbcTemplate jdbc, TransactionTemplate tx, ObligationRepository obligations, ObligationChangeLog changeLog,
                             CitedTextReader citedText, DocumentStatusService statuses, Simplifier simplifier, AiProperties props, Clock clock,
                             ObligationCheckBackfill checks) {
        this.jdbc = jdbc; this.tx = tx; this.obligations = obligations; this.changeLog = changeLog; this.citedText = citedText;
        this.statuses = statuses; this.simplifier = simplifier; this.props = props; this.clock = clock; this.checks = checks;
    }

    /** One document's candidates, as read before asking. */
    record DocumentDuties(long documentId, Header header, List<Candidate> duties) {}

    /** What a run did, as counts; the job turns these into its summary. */
    static final class Tally {
        int documentsDone, documentsFailed, documentsDeclined, documentsTooLong, waitingForText, documentsLeft;
        int dutiesDated, dutiesSorted, wordingsNotInText, sortsRejected;
        long inputTokens, outputTokens;

        Map<String, Object> asMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("documentsDone", documentsDone);
            m.put("documentsFailed", documentsFailed);
            m.put("documentsDeclined", documentsDeclined);
            m.put("documentsTooLong", documentsTooLong);
            m.put("waitingForText", waitingForText);
            m.put("documentsLeft", documentsLeft);
            m.put("dutiesDated", dutiesDated);
            m.put("dutiesSorted", dutiesSorted);
            m.put("wordingsNotInText", wordingsNotInText);
            m.put("sortsRejected", sortsRejected);
            m.put("inputTokens", inputTokens);
            m.put("outputTokens", outputTokens);
            return m;
        }
    }

    /** One run on the calling thread, sending at most {@code limit} documents. */
    public Map<String, Object> run(int limit) {
        if (!running.compareAndSet(false, true)) return Map.of("skipped", "a run is already going");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("startedAt", clock.instant().toString());
        Tally tally = new Tally();
        Set<Long> stored = new HashSet<>();
        try {
            CitedTextReader.Session texts = citedText.open();
            int sent = 0, failedInARow = 0;
            for (DocumentDuties doc : candidates()) {
                CitedText text = texts.of(doc.documentId());
                List<Candidate> asked = DutyPassRules.withText(doc.duties(), text);
                if (asked.isEmpty()) { tally.waitingForText++; continue; }
                if (sent >= limit) { tally.documentsLeft++; continue; } // keep counting what waits
                sent++;
                Reply<DutyPassResult> reply = ask(doc, asked, text);
                tally.inputTokens += reply.inputTokens();
                tally.outputTokens += reply.outputTokens();
                if (reply.isFailed()) {
                    tally.documentsFailed++;
                    log.warn("AI duty pass failed for document {}: {}", doc.documentId(), reply.outcome());
                    if (++failedInARow >= STOP_AFTER_FAILURES) {
                        result.put("stoppedEarly", STOP_AFTER_FAILURES + " documents failed in a row");
                        break;
                    }
                    continue; // not marked: tried again next run
                }
                failedInARow = 0;
                countOutcome(reply, tally);
                tx.executeWithoutResult(s -> store(asked, reply, text, tally));
                stored.add(doc.documentId());
            }
        } catch (Exception e) {
            log.warn("AI duty pass stopped: {}", e.toString());
            result.put("error", Objects.toString(e.getMessage(), e.getClass().getSimpleName()));
        } finally {
            recheck(stored);
            result.putAll(tally.asMap());
            result.put("finishedAt", clock.instant().toString());
            running.set(false);
        }
        log.info("AI duty pass: {}", result);
        return result;
    }

    /** New due wording changes the "due rule read" check, so the touched documents' checks are worked out again now. */
    private void recheck(Set<Long> documents) {
        if (checks == null || documents.isEmpty()) return;
        try {
            checks.recompute(documents);
        } catch (RuntimeException e) {
            log.warn("Checks not worked out again after the AI duty pass: {}", e.toString());
        }
    }

    private static void countOutcome(Reply<DutyPassResult> reply, Tally tally) {
        switch (reply.outcome()) {
            case Reply.DONE -> tally.documentsDone++;
            case TOO_LONG -> tally.documentsTooLong++;
            default -> tally.documentsDeclined++;
        }
    }

    private Reply<DutyPassResult> ask(DocumentDuties doc, List<Candidate> asked, CitedText text) {
        String prompt = DutyPassRules.prompt(doc.header(), asked, text);
        if (prompt.length() > props.getMaxInputChars()) return new Reply<>(null, TOO_LONG, null, 0, 0);
        try {
            return simplifier.fillDuties(DutyPassRules.SYSTEM, prompt);
        } catch (RuntimeException e) {
            return Reply.failed(e.getClass().getSimpleName() + " " + Objects.toString(e.getMessage(), ""), simplifier.model(), 0, 0);
        }
    }

    /** Live documents' candidates, grouped by document in id order. */
    List<DocumentDuties> candidates() {
        DocumentStatusService.Statuses today = statuses.all();
        Map<Long, DocumentDuties> byDoc = new LinkedHashMap<>();
        jdbc.query(CANDIDATES, rs -> {
            long docId = rs.getLong("document_id");
            var status = today.byId().get(docId);
            if (status == null || !status.live()) return;
            DocumentDuties doc = byDoc.get(docId);
            if (doc == null) {
                Date dated = rs.getDate("issued_on");
                doc = new DocumentDuties(docId, new Header(rs.getString("doc_type"), rs.getString("doc_title"),
                        dated == null ? null : dated.toLocalDate()), new ArrayList<>());
                byDoc.put(docId, doc);
            }
            doc.duties().add(new Candidate(rs.getLong("id"), rs.getString("code"), rs.getString("title"), rs.getString("plain"),
                    rs.getString("para"), rs.getBoolean("needs_due"), rs.getBoolean("needs_sort")));
        });
        return List.copyOf(byDoc.values());
    }

    /**
     * Keeps what the answer may keep, row by row as each stands now, and marks every duty asked about. Runs inside
     * the caller's transaction.
     */
    void store(List<Candidate> asked, Reply<DutyPassResult> reply, CitedText text, Tally tally) {
        Instant now = clock.instant();
        Map<String, DutyPassResult.Item> items = DutyPassRules.byCode(reply.result());
        for (Obligation o : obligations.findAllById(asked.stream().map(Candidate::id).toList())) {
            Optional<Candidate> candidate = DutyPassRules.candidate(o);
            if (candidate.isEmpty()) continue; // an editor or another run got there first
            o.dueAiCheckedAt = now;
            Verdict v = DutyPassRules.judge(candidate.get(), items.get(o.code), text.sourcesFor(o.para));
            if (v.wordingNotInText()) tally.wordingsNotInText++;
            if (v.sortRejected()) tally.sortsRejected++;
            if (!v.changesAnything()) continue;
            Map<String, ObligationText.FieldChange> fields = apply(o, v);
            if (v.due() != null) tally.dutiesDated++;
            if (fields.containsKey("dutyType") || fields.containsKey("functions")) tally.dutiesSorted++;
            changeLog.changed(o, o.document, ACTOR, fields);
        }
    }

    /** Applies a verdict and returns what a reader sees change. Review state is left as it is. */
    static Map<String, ObligationText.FieldChange> apply(Obligation o, Verdict v) {
        ObligationText before = ObligationText.of(o);
        DutyClassification sortedBefore = o.classification();
        if (v.due() != null) o.applyDueRule(v.due());
        Map<String, ObligationText.FieldChange> fields = new LinkedHashMap<>(before.changesTo(ObligationText.of(o)));
        if (v.sort() != null) {
            o.classify(v.sort(), ClassifiedBy.AI);
            fields.putAll(DutyClassification.changes(sortedBefore, v.sort()));
        }
        return fields;
    }
}
