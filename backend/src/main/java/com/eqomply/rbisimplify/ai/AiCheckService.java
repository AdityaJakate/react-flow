package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.ai.Simplifier.Reply;
import com.eqomply.rbisimplify.document.DocumentStatusService;
import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.eqomply.rbisimplify.obligation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The AI checker: for one AI duty and the exact sentence it cites, asks the model whether the sentence supports it,
 * partly supports it or doesn't (with a one-line reason). The answer is kept (table obligation_check) and never sets a
 * label: "partly" or "does not support" moves the duty up the review queue and lowers "passed automatic checks" to "AI
 * draft"; nothing it says can raise a label. A run asks about live AI duties with a quote that are calendar-bound
 * (fixed, recurring or takes-effect due) or whose document was issued in the last 30 days, or the duties of the
 * documents named; a line already asked about in the same words isn't asked again. Each document's requests are one
 * ai_run row, so the monthly AI budget counts them and stops a run.
 */
@Service
public class AiCheckService {
    private static final Logger log = LoggerFactory.getLogger(AiCheckService.class);
    public static final String JOB = "ai-check";
    public static final String PROMPT_VERSION = "1";
    static final int STOP_AFTER_FAILURES = 5;
    static final int RECENT_DAYS = 30;
    static final int PARAGRAPH_CHARS = 4000;

    static final String SYSTEM = """
            You check one duty that was written in plain English from a Reserve Bank of India text, against the exact sentence
            of RBI's text it cites. Read only the sentence and the paragraph given; do not use outside knowledge.
            supports: the sentence says everything the duty says (who must act, what, by when, numbers and conditions).
            partly: the duty adds, drops or changes something the sentence says, such as a number, a date, a condition,
            who it covers, or must against may.
            does_not_support: the sentence does not set this duty.
            Give one short plain sentence as the reason.""";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ObligationRepository obligations;
    private final DocumentStatusService statuses;
    private final Simplifier simplifier;
    private final AiProperties props;
    private final AiRunLog runs;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean();

    public AiCheckService(JdbcTemplate jdbc, TransactionTemplate tx, ObligationRepository obligations, DocumentStatusService statuses,
                          Simplifier simplifier, AiProperties props, AiRunLog runs, Clock clock) {
        this.jdbc = jdbc; this.tx = tx; this.obligations = obligations; this.statuses = statuses; this.simplifier = simplifier;
        this.props = props; this.runs = runs; this.clock = clock;
    }

    /** One duty to ask about. */
    record Candidate(long id, String code, long documentId) {}

    /** What a run did, as counts; the job turns these into its summary. */
    static final class Tally {
        int dutiesChecked, supports, partly, doesNotSupport, skippedUnchanged, documents, failed, left;
        long inputTokens, outputTokens;

        Map<String, Object> asMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("dutiesChecked", dutiesChecked);
            m.put("supports", supports);
            m.put("partly", partly);
            m.put("doesNotSupport", doesNotSupport);
            m.put("skippedUnchanged", skippedUnchanged);
            m.put("documents", documents);
            m.put("failed", failed);
            m.put("dutiesLeft", left);
            m.put("inputTokens", inputTokens);
            m.put("outputTokens", outputTokens);
            return m;
        }
    }

    /**
     * One run on the calling thread.
     *
     * @param documentCodes only these documents' duties; empty for the usual choice
     */
    public Map<String, Object> run(List<String> documentCodes, int limit) {
        if (!running.compareAndSet(false, true)) return Map.of("skipped", "a run is already going");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("startedAt", clock.instant().toString());
        Tally tally = new Tally();
        try {
            Map<Long, List<Candidate>> byDoc = candidates(documentCodes);
            int asked = 0, failedInARow = 0;
            outer:
            for (var e : byDoc.entrySet()) {
                Instant started = clock.instant();
                long in = 0, out = 0;
                int done = 0, failed = 0;
                String stopped = null;
                List<String> prompts = new ArrayList<>();
                Map<Long, String> asks = prompts(e.getValue());
                for (Candidate c : e.getValue()) {
                    if (asked >= limit) { tally.left++; continue; }
                    String prompt = asks.get(c.id());
                    if (prompt == null) continue;
                    String sha = QuoteSpan.sha(PROMPT_VERSION + "\n" + prompt);
                    if (askedBefore(c.code(), sha)) { tally.skippedUnchanged++; continue; }
                    if (runs.budgetReached(props.getMonthlyTokenBudget())) { stopped = AiRunLog.BUDGET_REACHED; }
                    if (stopped != null) {
                        result.put("stoppedEarly", stopped);
                        record(e.getKey(), started, in, out, done, failed, prompts, stopped);
                        break outer;
                    }
                    asked++;
                    prompts.add(prompt);
                    Reply<DutyCheckResult> reply = ask(prompt);
                    in += reply.inputTokens(); out += reply.outputTokens();
                    tally.inputTokens += reply.inputTokens(); tally.outputTokens += reply.outputTokens();
                    String verdict = reply.result() == null ? null : verdict(reply.result().verdict());
                    if (verdict == null) {
                        failed++; tally.failed++;
                        if (reply.isFailed() && ++failedInARow >= STOP_AFTER_FAILURES) {
                            result.put("stoppedEarly", STOP_AFTER_FAILURES + " checks failed in a row");
                            record(e.getKey(), started, in, out, done, failed, prompts, null);
                            break outer;
                        }
                        continue;
                    }
                    failedInARow = 0;
                    String reason = cut(Objects.toString(reply.result().reason(), "").strip(), 500);
                    String model = reply.model();
                    tx.executeWithoutResult(s -> store(c.id(), verdict, reason, model, sha));
                    done++; tally.dutiesChecked++;
                    switch (verdict) {
                        case Obligation.AI_CHECK_SUPPORTS -> tally.supports++;
                        case Obligation.AI_CHECK_PARTLY -> tally.partly++;
                        default -> tally.doesNotSupport++;
                    }
                }
                if (!prompts.isEmpty()) {
                    tally.documents++;
                    record(e.getKey(), started, in, out, done, failed, prompts, null);
                }
            }
        } catch (Exception e) {
            log.warn("AI checker stopped: {}", e.toString());
            result.put("error", Objects.toString(e.getMessage(), e.getClass().getSimpleName()));
        } finally {
            result.putAll(tally.asMap());
            result.put("finishedAt", clock.instant().toString());
            running.set(false);
        }
        log.info("AI checker: {}", result);
        return result;
    }

    /** Each live candidate's prompt, read in one transaction for the document (its text is loaded once). */
    private Map<Long, String> prompts(List<Candidate> candidates) {
        return tx.execute(s -> {
            Map<Long, String> out = new HashMap<>();
            ParagraphIndex index = null;
            for (Obligation o : obligations.findAllById(candidates.stream().map(Candidate::id).toList())) {
                if (o.retired()) continue;
                if (index == null) index = ParagraphIndex.of(o.document);
                String p = prompt(o, index);
                if (p != null) out.put(o.id, p);
            }
            return out;
        });
    }

    private Reply<DutyCheckResult> ask(String prompt) {
        try {
            return simplifier.checkDuty(SYSTEM, prompt);
        } catch (RuntimeException e) {
            return Reply.failed(e.getClass().getSimpleName() + " " + Objects.toString(e.getMessage(), ""), simplifier.model(), 0, 0);
        }
    }

    /** The answer's verdict as stored, or null when it isn't one of the three. */
    static String verdict(String v) {
        if (v == null) return null;
        String s = v.strip().toLowerCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        return switch (s) {
            case Obligation.AI_CHECK_SUPPORTS, Obligation.AI_CHECK_PARTLY, Obligation.AI_CHECK_DOES_NOT_SUPPORT -> s;
            default -> null;
        };
    }

    /**
     * What the model is sent about one duty: its title, plain line and due wording, the exact sentence it cites, and
     * the cited paragraph around it when RBI's text is stored. Null when there is no sentence to check against.
     */
    static String prompt(Obligation o, ParagraphIndex index) {
        String sentence = o.quoteSentence();
        if (sentence == null || sentence.isBlank()) return null;
        StringBuilder b = new StringBuilder();
        b.append("Duty: ").append(Objects.toString(o.title, "")).append('\n');
        if (o.plain != null && !o.plain.isBlank()) b.append("In plain words: ").append(o.plain.strip()).append('\n');
        if (o.dueText != null && !o.dueText.isBlank()) b.append("When: ").append(o.dueText.strip()).append('\n');
        b.append("\nRBI's sentence").append(o.address != null ? " (" + o.address + ")" : o.para != null ? " (para " + o.para + ")" : "")
                .append(":\n").append(sentence.strip()).append('\n');
        List<String> paras = index.sourcesFor(o.quotePara != null ? o.quotePara : o.para);
        if (!paras.isEmpty()) b.append("\nThe paragraph it is in:\n").append(cut(String.join("\n\n", paras), PARAGRAPH_CHARS)).append('\n');
        return b.toString();
    }

    private boolean askedBefore(String code, String sha) {
        Integer n = jdbc.queryForObject("select count(*) from obligation_check where obligation_code = ? and input_sha = ? and prompt_version = ?",
                Integer.class, code, sha, PROMPT_VERSION);
        return n != null && n > 0;
    }

    /** Keeps the answer and puts it on the duty. Runs inside the caller's transaction. */
    void store(long id, String verdict, String reason, String model, String sha) {
        Obligation o = obligations.findById(id).orElse(null);
        if (o == null) return;
        Instant now = clock.instant();
        jdbc.update("insert into obligation_check (obligation_code, verdict, reason, model, prompt_version, input_sha, at) values (?, ?, ?, ?, ?, ?, ?)",
                o.code, verdict, reason, cut(model, 60), PROMPT_VERSION, sha, Timestamp.from(now));
        o.aiCheck = verdict;
        o.aiCheckAt = now;
    }

    private void record(long documentId, Instant started, long in, long out, int done, int failed, List<String> prompts, String stopped) {
        String outcome = stopped != null ? "Stopped early" : done > 0 || failed == 0 ? "Done" : "Failed";
        runs.record(new AiRunLog.Row(documentId, JOB, simplifier.provider(), simplifier.model(), PROMPT_VERSION,
                QuoteSpan.sha(String.join("\n---\n", prompts)), started, clock.instant(), outcome, in, out, prompts.size(), done,
                failed == 0 ? Map.of() : Map.of("no usable answer", failed), stopped, null, false, null));
    }

    /**
     * The duties a run asks about, by document, newest document first: live AI duties with a quote on live documents
     * that are calendar-bound or whose document was issued in the last 30 days; or every such duty of the named documents.
     */
    Map<Long, List<Candidate>> candidates(List<String> documentCodes) {
        var today = statuses.all();
        LocalDate since = LocalDate.now(clock).minusDays(RECENT_DAYS);
        StringBuilder sql = new StringBuilder("""
                select o.id, o.code, o.document_id from obligation o join document d on d.id = o.document_id
                 where o.source = 'ai' and o.retired_at is null and o.quote is not null and d.published""");
        List<Object> args = new ArrayList<>();
        if (documentCodes != null && !documentCodes.isEmpty()) {
            sql.append(" and d.code in (").append(String.join(",", Collections.nCopies(documentCodes.size(), "?"))).append(")");
            args.addAll(documentCodes);
        } else {
            sql.append(" and (o.due_kind in ('fixed', 'recurring', 'takes_effect') or d.issued_on >= ?)");
            args.add(java.sql.Date.valueOf(since));
        }
        sql.append(" order by d.issued_on desc nulls last, d.id, o.sort_order, o.id");
        Map<Long, List<Candidate>> out = new LinkedHashMap<>();
        jdbc.query(sql.toString(), rs -> {
            long docId = rs.getLong(3);
            var st = today.byId().get(docId);
            if (st == null || !st.live()) return;
            out.computeIfAbsent(docId, k -> new ArrayList<>()).add(new Candidate(rs.getLong(1), rs.getString(2), docId));
        }, args.toArray());
        return out;
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    /** What the admin's How it works page says about the AI checker. Keep it true when the rules above change. */
    @Component
    @Order(39)
    public static final class Description extends PartDescription {
        public Description() {
            super("ai-checker", "AI checker: does the sentence support the duty?",
                    "Check duties against RBI's sentence with AI, run by hand from the Jobs page.",
                    List.of(
                            "For one AI duty at a time, the model is sent the duty's title, plain line and due wording, the exact sentence it cites and that paragraph, and answers supports, partly or does not support, with a one-line reason.",
                            "It asks about duties with a date that reaches the calendar (fixed, recurring or takes effect), duties of documents issued in the last 30 days, or the duties of the documents named in the run.",
                            "A duty already asked about in the same words is not asked again.",
                            "The answer never sets a label. \"Partly\" or \"does not support\" moves the duty up the review queue with the reason beside it, and a line that passed every automatic check goes back to \"AI draft\". \"Supports\" changes nothing.",
                            "Each document's questions are one AI reading record, and the monthly AI budget stops a run.",
                            "It is kept only if it catches at least 30% of the hand-checked set's mismatches that the rules miss; the Accuracy page shows that catch rate once the checker has run on the set."),
                    List.of(
                            "The model can be wrong both ways: a \"supports\" is not a check by a person.",
                            "Without an AI key it can't run, and the catch rate stays empty.",
                            "A duty with no quote can't be checked."));
        }
    }
}
