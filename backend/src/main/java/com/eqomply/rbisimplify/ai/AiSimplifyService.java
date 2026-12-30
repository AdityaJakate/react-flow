package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.document.Chapter;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.document.Paragraph;
import com.eqomply.rbisimplify.obligation.ClassificationBackfill;
import com.eqomply.rbisimplify.obligation.ParagraphIndex;
import com.eqomply.rbisimplify.obligation.QuoteAnchor;
import com.eqomply.rbisimplify.obligation.QuoteSpan;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Simplifies each RBI document with AI once its full text is in the database: a plain summary, what it changes,
 * the obligations it sets and the penalties it states, using whichever provider {@link AiConfig} picked. Every
 * obligation and penalty must point to a paragraph that exists in the text, or it is dropped; each obligation carries that paragraph's own RBI wording beside the plain one.
 * Reading a document again keeps the codes of the obligations it still finds (see {@link AiObligationSync}).
 * Documents an editor already wrote up are left alone. Every reading is recorded in {@link AiRunLog}; a shadow run
 * ({@link RunOptions#shadow()}) puts its duties in obligation_candidate for an editor to compare, promote or discard,
 * and changes nothing in the register.
 */
@Service
public class AiSimplifyService {
    private static final Logger log = LoggerFactory.getLogger(AiSimplifyService.class);
    /** The most duties kept from one AI call (a whole document, or one part of a long one); a call at this many may have more. */
    public static final int MAX_OBLIGATIONS = 25;
    /** Bump whenever {@link #SYSTEM}, {@link #prompt} or the answer's schema changes, so each reading says which prompt it had. */
    public static final String PROMPT_VERSION = "10";
    /** The job id runs are recorded under. */
    public static final String JOB = "ai-simplify";

    static final String SYSTEM = """
            You simplify Reserve Bank of India documents (Master Directions, master circulars, circulars, amendments and \
            notifications) for compliance officers at Indian banks, NBFCs and other regulated entities.

            Work only from the document text you are given. Write plain English that someone who is not a lawyer understands. \
            Keep RBI's numbers, dates, amounts and section names exactly as written. Never add a fact, date, amount, duty or \
            penalty the text does not state, and never guess who the document covers. When the text is unclear, leave the \
            point out rather than guess.

            The text is split into paragraphs labelled [Para N], for example [Para 5.1] or [Para 12A]. Where a document \
            numbers its paragraphs again in each chapter, the label names the chapter too, for example [Para IV/2]. When you \
            cite paragraphs, copy the label's text exactly ("5.1", "IV/2", "Intro") and never shorten it: "2" alone does not \
            say which chapter. When one clause, proviso or Explanation of a paragraph sets an obligation, add it after the             label as RBI prints it in the text, for example "IV/2(1)(b)", "5.1(ii)", "5.1 proviso" or "7 Explanation 1";             never name a clause the text does not print. Every obligation and penalty must cite at least one paragraph that says it, and every summary \
            sentence cites the paragraphs it comes from. For each obligation, also copy word for word the one sentence or \
            clause of the cited text that sets it.

            Penalties: list only what this text itself says happens on non-compliance, for example a penalty under a named \
            section of the Banking Regulation Act or the RBI Act. If the text says nothing about consequences, return an \
            empty list.""";

    private final DocumentRepository documents;
    private final AiObligationSync sync;
    private final Simplifier simplifier;
    private final AiProperties props;
    private final TransactionTemplate tx;
    private final JdbcTemplate jdbc;
    private final ClassificationBackfill classification;
    private final ObjectMapper json = new ObjectMapper();
    private final AiRunLog runs;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile Map<String, Object> lastRun = Map.of();

    @Autowired
    public AiSimplifyService(DocumentRepository documents, AiObligationSync sync, Simplifier simplifier,
                             AiProperties props, TransactionTemplate tx, JdbcTemplate jdbc, ClassificationBackfill classification,
                             AiRunLog runs, Clock clock) {
        this.documents = documents; this.sync = sync; this.simplifier = simplifier;
        this.props = props; this.tx = tx; this.jdbc = jdbc; this.classification = classification;
        this.runs = runs; this.clock = clock;
    }

    /** Without a run record: for tests that build the service by hand. */
    public AiSimplifyService(DocumentRepository documents, AiObligationSync sync, Simplifier simplifier,
                             AiProperties props, TransactionTemplate tx, JdbcTemplate jdbc, ClassificationBackfill classification) {
        this(documents, sync, simplifier, props, tx, jdbc, classification, AiRunLog.NONE, Clock.systemUTC());
    }

    /**
     * How a run picks and stores documents. {@code shadow}: answers go to obligation_candidate, not the register.
     * {@code documents}: the codes to read; empty means the usual choice (documents not read yet, or for a shadow run,
     * documents read with an older prompt version).
     */
    public record RunOptions(boolean shadow, List<String> documents) {
        public static final RunOptions LIVE = new RunOptions(false, List.of());

        public RunOptions {
            documents = documents == null ? List.of() : List.copyOf(documents);
        }
    }

    /** One run on the calling thread. The schedule and the admin buttons start it through the jobs package. */
    public Map<String, Object> run(int limit) {
        return run(limit, RunOptions.LIVE);
    }

    /** {@link #run(int)}, as a shadow run or for named documents. */
    public Map<String, Object> run(int limit, RunOptions options) {
        if (!running.compareAndSet(false, true)) return Map.of("skipped", "a run is already going");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("startedAt", Instant.now().toString());
        result.put("promptVersion", PROMPT_VERSION);
        if (options.shadow()) result.put("shadow", true);
        Map<String, Integer> outcomes = new TreeMap<>();
        Map<String, Integer> dropped = new TreeMap<>();
        long[] tokens = new long[2];
        int failedInARow = 0;
        int calls = 0;
        try {
            for (Long id : pick(limit, options, result)) {
                Read read = readOne(id, options);
                calls += read.calls();
                tokens[0] += read.inputTokens(); tokens[1] += read.outputTokens();
                if (read.stoppedEarly() != null) { result.put("stoppedEarly", read.stoppedEarly()); break; }
                outcomes.merge(read.outcome(), 1, Integer::sum);
                read.dropped().forEach((why, n) -> dropped.merge(why, n, Integer::sum));
                failedInARow = "Failed".equals(read.outcome()) ? failedInARow + 1 : 0;
                if (failedInARow >= 5) { result.put("stoppedEarly", "5 documents failed in a row"); break; }
            }
        } catch (Exception e) {
            log.warn("AI simplification stopped: {}", e.toString());
            result.put("error", Objects.toString(e.getMessage(), e.getClass().getSimpleName()));
        } finally {
            if (!options.shadow()) refreshPenalisedThemesAfter(outcomes);
            result.put("outcomes", outcomes);
            result.put("dutiesDropped", dropped);
            result.put("aiCalls", calls);
            result.put("inputTokens", tokens[0]);
            result.put("outputTokens", tokens[1]);
            result.put("finishedAt", Instant.now().toString());
            lastRun = result;
            running.set(false);
        }
        return result;
    }

    /** What reading one document did: its outcome, the AI calls and tokens, why duties were dropped, and a budget stop. */
    private record Read(String outcome, int calls, long inputTokens, long outputTokens, Map<String, Integer> dropped, String stoppedEarly) {
        static Read of(String outcome) { return new Read(outcome, 0, 0, 0, Map.of(), null); }
    }

    /** One AI call of a document read in parts. */
    private record Call(ChapterReading.Part part, Simplifier.Answer answer, Instant started, Instant finished) {}

    /** Reads one document: unchanged, in one call, or one call per part ({@link ChapterReading}). */
    private Read readOne(long id, RunOptions options) {
        Instant started = clock.instant();
        ChapterReading.Plan plan = tx.execute(s -> ChapterReading.plan(documents.findById(id).orElseThrow(), props.getChunkChars()));
        String sha = plan == null ? null : plan.inputSha();
        if (plan != null && !options.shadow() && sameAsLastReading(id, sha)) {
            tx.executeWithoutResult(s -> documents.findById(id).orElseThrow().aiStatus = Simplifier.Reply.DONE);
            runs.record(row(id, started, sha, new Simplifier.Answer(null, UNCHANGED, null, 0, 0), null, null, false, null));
            return Read.of(UNCHANGED);
        }
        if (plan != null && plan.inParts()) return readInParts(id, plan, options, started, sha);
        Simplifier.Answer a;
        if (plan == null) {
            a = new Simplifier.Answer(null, "Skipped", null, 0, 0);
        } else if (plan.whole().length() > props.getMaxInputChars()) {
            a = new Simplifier.Answer(null, "Too long", null, 0, 0);
        } else if (runs.budgetReached(props.getMonthlyTokenBudget())) {
            runs.record(row(id, started, sha, new Simplifier.Answer(null, STOPPED_EARLY, null, 0, 0), null, AiRunLog.BUDGET_REACHED,
                    options.shadow(), null));
            return new Read(STOPPED_EARLY, 0, 0, 0, Map.of(), AiRunLog.BUDGET_REACHED);
        } else {
            a = call(id, SYSTEM, plan.whole());
        }
        Simplifier.Answer answer = a;
        StoreReport stored = options.shadow()
                ? tx.execute(s -> storeShadow(documents.findById(id).orElseThrow(), answer, started, sha, null).report())
                : tx.execute(s -> storeWithReport(documents.findById(id).orElseThrow(), answer));
        if (!options.shadow() && stored != null) {
            AiRunLog.Row r = row(id, started, sha, answer, stored, null, false, null);
            runs.record(withCap(r, answer.result() != null && stored.dutiesKept() >= MAX_OBLIGATIONS));
        }
        afterLiveReading(id, options, stored);
        int calls = plan == null || answer.outcome().equals("Too long") ? 0 : 1;
        return new Read(stored.outcome(), calls, a.inputTokens(), a.outputTokens(), stored.dropped(), null);
    }

    /**
     * Reads a document one part per call, the same prefix first each time. Only when every call answers are the parts'
     * duties put together and stored, once; otherwise nothing of the document is stored (the parts not read must not
     * retire their duties). Each call gets its own run row under the document's.
     */
    private Read readInParts(long id, ChapterReading.Plan plan, RunOptions options, Instant started, String sha) {
        List<String> prompts = plan.prompts();
        List<Call> calls = new ArrayList<>();
        String system = SYSTEM + ChapterReading.PARTS_SYSTEM;
        String stop = null, notDone = null;
        long in = 0, out = 0;
        for (int i = 0; i < prompts.size(); i++) {
            if (prompts.get(i).length() > props.getMaxInputChars()) { notDone = "Too long"; break; }
            // This document's earlier parts are recorded only when it ends, so their tokens count here.
            if (runs.budgetReached(props.getMonthlyTokenBudget(), in + out)) { stop = AiRunLog.BUDGET_REACHED; break; }
            Instant callStarted = clock.instant();
            Simplifier.Answer a = call(id, system, prompts.get(i));
            calls.add(new Call(plan.parts().get(i), a, callStarted, clock.instant()));
            in += a.inputTokens(); out += a.outputTokens();
            if (a.result() == null || !Simplifier.Reply.DONE.equals(a.outcome())) {
                notDone = a.outcome().startsWith("Failed")
                        ? "Failed: part " + (i + 1) + " of " + prompts.size() + " (" + plan.parts().get(i).label() + "): " + a.outcome().substring("Failed: ".length())
                        : a.outcome();
                break;
            }
        }
        String model = calls.stream().map(c -> c.answer().model()).filter(Objects::nonNull).findFirst().orElse(simplifier.model());
        long tokensIn = in, tokensOut = out;
        if (stop != null) {
            String why = stop;
            tx.executeWithoutResult(s -> {
                long parent = runs.record(row(id, started, sha, new Simplifier.Answer(null, STOPPED_EARLY, model, tokensIn, tokensOut), null,
                        why, options.shadow(), null));
                recordCalls(id, parent, sha, calls, null, options.shadow());
            });
            return new Read(STOPPED_EARLY, calls.size(), in, out, Map.of(), stop);
        }
        String failed = notDone;
        Read read = tx.execute(s -> {
            Document d = documents.findById(id).orElseThrow();
            if (failed != null) {
                Simplifier.Answer whole = new Simplifier.Answer(null, failed, model, tokensIn, tokensOut);
                StoreReport stored = options.shadow() ? new StoreReport(failed.startsWith("Failed") ? "Failed" : failed, 0, 0, Map.of())
                        : storeWithReport(d, whole);
                long parent = runs.record(row(id, started, sha, whole, stored, null, options.shadow(), null));
                recordCalls(id, parent, sha, calls, null, options.shadow());
                return new Read(stored.outcome(), calls.size(), tokensIn, tokensOut, Map.of(), null);
            }
            List<Built> built = new ArrayList<>();
            for (Call c : calls) built.add(dutiesFrom(d, c.answer().result(), MAX_OBLIGATIONS));
            AiResult merged = ChapterReading.merge(merged(calls, built));
            Simplifier.Answer whole = new Simplifier.Answer(merged, Simplifier.Reply.DONE, model, tokensIn, tokensOut);
            Map<String, Integer> droppedInParts = new TreeMap<>();
            int returned = 0;
            for (Built b : built) { returned += b.returned(); b.dropped().forEach((k, v) -> droppedInParts.merge(k, v, Integer::sum)); }
            int duplicates = Math.max(0, built.stream().mapToInt(b -> b.duties().size()).sum() - merged.obligations().size());
            if (duplicates > 0) droppedInParts.merge(DROP_REPEATED, duplicates, Integer::sum);
            Parts parts = new Parts(returned, Map.copyOf(droppedInParts), built.stream().anyMatch(b -> b.duties().size() >= MAX_OBLIGATIONS));
            StoreReport report;
            long parent;
            if (options.shadow()) {
                ShadowStored stored = storeShadow(d, whole, started, sha, parts);
                report = stored.report();
                parent = stored.runId();
            } else {
                StoreReport stored = storeWithReport(d, whole);
                report = new StoreReport(stored.outcome(), returned, stored.dutiesKept(), parts.withDropped(stored.dropped()));
                parent = runs.record(withCap(row(id, started, sha, whole, report, null, false, null), parts.capHit()));
            }
            recordCalls(id, parent, sha, calls, built, options.shadow());
            return new Read(report.outcome(), calls.size(), tokensIn, tokensOut, report.dropped(), null);
        });
        afterLiveReading(id, options, read == null ? null : new StoreReport(read.outcome(), 0, 0, Map.of()));
        return read;
    }

    /** Each part's answer with only the duties its own limit kept, so the merged answer holds what was stored. */
    private static List<AiResult> merged(List<Call> calls, List<Built> built) {
        List<AiResult> out = new ArrayList<>();
        for (int i = 0; i < calls.size(); i++) {
            AiResult r = calls.get(i).answer().result();
            out.add(new AiResult(r.summary(), r.whatChanged(), built.get(i).keptRaw(), r.penalties()));
        }
        return out;
    }

    /** One run row per call of a document read in parts, under the document's row {@code parent}. */
    private void recordCalls(long documentId, long parent, String sha, List<Call> calls, List<Built> built, boolean shadow) {
        if (parent <= 0) return;
        for (int i = 0; i < calls.size(); i++) {
            Call c = calls.get(i);
            Built b = built == null ? null : built.get(i);
            Simplifier.Answer a = c.answer();
            String outcome = a.outcome().startsWith("Failed") ? "Failed" : a.outcome();
            String error = a.outcome().startsWith("Failed: ") ? trim(a.outcome().substring("Failed: ".length()), 300) : null;
            runs.record(new AiRunLog.Row(documentId, AiRunLog.CHAPTER_JOB, simplifier.provider(), a.model() != null ? a.model() : simplifier.model(),
                    PROMPT_VERSION, sha, c.started(), c.finished(), outcome, a.inputTokens(), a.outputTokens(),
                    b == null ? null : b.returned(), b == null ? null : b.duties().size(), b == null ? Map.of() : b.dropped(), null, error,
                    shadow, null, trim(c.part().label(), 200), b != null && b.duties().size() >= MAX_OBLIGATIONS, parent));
        }
    }

    private static AiRunLog.Row withCap(AiRunLog.Row r, boolean capHit) {
        return new AiRunLog.Row(r.documentId(), r.job(), r.provider(), r.model(), r.promptVersion(), r.inputSha(), r.startedAt(),
                r.finishedAt(), r.outcome(), r.inputTokens(), r.outputTokens(), r.dutiesReturned(), r.dutiesKept(), r.dutiesDropped(),
                r.stoppedEarly(), r.error(), r.shadow(), r.answer(), r.chunk(), capHit, r.parentRunId());
    }

    /** One AI call; a provider's exception is a failed answer. */
    private Simplifier.Answer call(long id, String system, String prompt) {
        try {
            return simplifier.simplify(system, prompt);
        } catch (RuntimeException e) {
            log.warn("AI simplification failed for document {}: {}", id, e.toString());
            return new Simplifier.Answer(null, "Failed: " + e.getClass().getSimpleName() + " " + Objects.toString(e.getMessage(), ""), simplifier.model(), 0, 0);
        }
    }

    /** Runs what waits for a new live reading of a document, such as the duty-sentence scan. Never fails the run. */
    private void afterLiveReading(long id, RunOptions options, StoreReport stored) {
        if (options.shadow() || stored == null || !Simplifier.Reply.DONE.equals(stored.outcome()) || afterReading == null) return;
        try {
            afterReading.accept(id);
        } catch (RuntimeException e) {
            log.warn("After the AI reading of document {}: {}", id, e.toString());
        }
    }

    /**
     * What runs after each document's new live reading (the duty-sentence scan, the defined terms and carve-outs);
     * none when not set. Each runs on its own; one failing doesn't stop the others.
     */
    private volatile java.util.function.LongConsumer afterReading;

    @Autowired(required = false)
    public void setAfterReading(List<AfterReading> after) {
        List<AfterReading> all = after == null ? List.of() : List.copyOf(after);
        this.afterReading = all.isEmpty() ? null : id -> {
            for (AfterReading a : all) {
                try {
                    a.afterReading(id);
                } catch (RuntimeException e) {
                    log.warn("After the AI reading of document {} ({}): {}", id, a.getClass().getSimpleName(), e.toString());
                }
            }
        };
    }

    /** A bean that wants to know when a document has a new live reading. */
    public interface AfterReading {
        void afterReading(long documentId);
    }

    /** The fingerprint of what reading {@code d} now sends the AI, as its run rows record it; null when nothing would be sent. */
    public String inputSha(Document d) {
        ChapterReading.Plan plan = ChapterReading.plan(d, props.getChunkChars());
        return plan == null ? null : plan.inputSha();
    }

    /** How many duties storing an answer for {@code d} keeps at most: 25 a call. */
    int capFor(Document d) {
        ChapterReading.Plan plan = ChapterReading.plan(d, props == null ? ChapterReading.DEFAULT_CHUNK_CHARS : props.getChunkChars());
        return MAX_OBLIGATIONS * (plan == null ? 1 : plan.calls());
    }

    static final String UNCHANGED = "Unchanged";
    static final String STOPPED_EARLY = "Stopped early";

    /** The documents this run reads: the named ones (unknown codes listed in the result), else the usual choice. */
    private List<Long> pick(int limit, RunOptions options, Map<String, Object> result) {
        if (!options.documents().isEmpty()) {
            List<Long> ids = new ArrayList<>();
            List<String> unknown = new ArrayList<>();
            for (String code : options.documents()) {
                documents.findByCode(code.strip()).ifPresentOrElse(d -> ids.add(d.id), () -> unknown.add(code));
            }
            if (!unknown.isEmpty()) result.put("notFound", unknown);
            return ids.stream().distinct().limit(Math.max(limit, 0)).toList();
        }
        return options.shadow() ? runs.idsForShadow(limit) : documents.findIdsToSimplify(PageRequest.of(0, limit));
    }

    /** The text the AI would be sent, and the prompt, are those of the document's last good reading. */
    private boolean sameAsLastReading(long documentId, String sha) {
        return runs.lastDone(documentId).filter(last -> Objects.equals(last.inputSha(), sha)
                && PROMPT_VERSION.equals(last.promptVersion())).isPresent();
    }

    /** The run record for one document. */
    private AiRunLog.Row row(long documentId, Instant started, String sha, Simplifier.Answer a, StoreReport stored,
                             String stoppedEarly, boolean shadow, JsonNode answer) {
        String outcome = stored != null ? stored.outcome() : a.outcome().startsWith("Failed") ? "Failed" : a.outcome();
        String error = a.outcome().startsWith("Failed: ") ? trim(a.outcome().substring("Failed: ".length()), 300) : null;
        return new AiRunLog.Row(documentId, JOB, simplifier == null ? null : simplifier.provider(),
                a.model() != null ? a.model() : simplifier == null ? null : simplifier.model(), PROMPT_VERSION, sha, started, clock.instant(),
                outcome, a.inputTokens(), a.outputTokens(), stored == null || a.result() == null ? null : stored.dutiesReturned(),
                stored == null || a.result() == null ? null : stored.dutiesKept(), stored == null ? Map.of() : stored.dropped(),
                stoppedEarly, error, shadow, answer);
    }

    /** What the parts of a document read in parts gave together: duties returned, why some were dropped, and a cap hit. */
    record Parts(int returned, Map<String, Integer> dropped, boolean capHit) {
        Map<String, Integer> withDropped(Map<String, Integer> more) {
            Map<String, Integer> out = new TreeMap<>(dropped);
            more.forEach((k, v) -> out.merge(k, v, Integer::sum));
            return Map.copyOf(out);
        }
    }

    /** A shadow run's report and its run row. */
    record ShadowStored(StoreReport report, long runId) {}

    /**
     * A shadow run's answer: recorded with the AI's whole reading, and its duties written to obligation_candidate in
     * place of any earlier shadow duties of the document still waiting. The document and its register don't change.
     * {@code parts}: for a document read in parts, what the parts gave together (null for one call).
     */
    ShadowStored storeShadow(Document d, Simplifier.Answer a, Instant started, String sha, Parts parts) {
        String outcome = a.outcome().startsWith("Failed") ? "Failed" : a.outcome();
        Built built = a.result() == null ? null : dutiesFrom(d, a.result(), capFor(d));
        StoreReport report = built == null ? new StoreReport(outcome, 0, 0, Map.of())
                : parts != null ? new StoreReport(outcome, parts.returned(), built.duties().size(), parts.withDropped(built.dropped()))
                : new StoreReport(outcome, built.returned(), built.duties().size(), Map.copyOf(built.dropped()));
        JsonNode answer = a.result() == null ? null : json.valueToTree(a.result());
        boolean capHit = parts != null ? parts.capHit() : built != null && built.duties().size() >= MAX_OBLIGATIONS;
        long runId = runs.record(withCap(row(d.id, started, sha, a, report, null, true, answer), capHit));
        if (built != null && runId > 0) runs.replaceCandidates(d.id, runId, built.duties());
        return new ShadowStored(report, runId);
    }

    /**
     * New duties and penalty notes: mark the penalised themes now rather than at the next morning's backfill. Runs
     * whether or not the run stopped early; a failure here is logged and never hides the run's own result.
     */
    private void refreshPenalisedThemesAfter(Map<String, Integer> outcomes) {
        if (!outcomes.containsKey("Done")) return;
        try {
            classification.refreshPenalisedThemes();
        } catch (RuntimeException e) {
            log.warn("Penalised themes not refreshed after the AI run: {}", e.toString());
        }
    }

    public Map<String, Object> status() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("running", running.get());
        s.put("enabled", props.isEnabled());
        s.put("keySet", simplifier.available());
        s.put("provider", simplifier.provider());
        s.put("model", simplifier.model());
        if (!simplifier.available()) s.put("problem", Objects.requireNonNullElse(simplifier.problem(), "No API key is set."));
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbc.query("select coalesce(ai_status, 'Not done yet') s, count(*) n from document where text_status = 'Loaded' group by 1 order by 1",
                rs -> { counts.put(rs.getString("s"), rs.getLong("n")); });
        s.put("documents", counts);
        s.put("lastRun", lastRun);
        return s;
    }

    /** The document as the model reads it, or null when there's nothing for the AI to do. */
    static String prompt(Document d) {
        if (d.summaryKind == null && d.summary != null && !d.summary.isEmpty()) return null; // an editor wrote it up
        StringBuilder b = new StringBuilder();
        b.append("Type: ").append(d.docType).append('\n');
        b.append("Title: ").append(d.title).append('\n');
        if (d.refNo != null) b.append("Ref no: ").append(d.refNo).append('\n');
        b.append("Dated: ").append(d.issuedOn).append('\n');
        if (d.addressee != null) b.append("Addressed to: ").append(d.addressee).append('\n');
        b.append("\n<document_text>\n");
        if (d.preamble != null && !d.preamble.isBlank()) b.append("[Para Intro]\n").append(d.preamble.strip()).append("\n\n");
        int paras = 0;
        ParagraphIndex index = ParagraphIndex.of(d);
        for (Chapter c : d.chapters) {
            if (c.name != null && !c.name.isBlank()) b.append("## ").append(c.name).append("\n\n");
            for (Paragraph p : c.paragraphs) {
                String label = index.label(new ParagraphIndex.Para(p.no, c.code, c.name, p.body));
                b.append("[Para ").append(label == null ? Objects.toString(p.no, "") : label).append("]");
                if (p.heading != null && !p.heading.isBlank()) b.append(' ').append(p.heading);
                b.append('\n').append(Objects.toString(p.body, "").strip()).append("\n\n");
                paras++;
            }
        }
        if (paras == 0) return null;
        b.append("</document_text>\n\nSimplify this document.");
        return b.toString();
    }

    /**
     * What storing one answer did: the outcome ("Done", "Failed", ...), how many duties the AI returned and how many
     * were kept, and why the others were dropped, by reason.
     */
    public record StoreReport(String outcome, int dutiesReturned, int dutiesKept, Map<String, Integer> dropped) {}

    static final String DROP_NO_TITLE = "no title";
    static final String DROP_NO_PARAGRAPH = "cites no paragraph in the text";
    static final String DROP_AMBIGUOUS = "cites a paragraph number used in more than one chapter";
    static final String DROP_OVER_LIMIT = "over the limit of " + MAX_OBLIGATIONS;
    static final String DROP_REPEATED = "given again in another part";

    /** Saves an answer, keeping only obligations and penalties that cite paragraphs found in the text. */
    public String store(Document d, Simplifier.Answer a) {
        return storeWithReport(d, a).outcome();
    }

    /**
     * {@link #store}, with what was kept and dropped. A duty whose citation is a paragraph number used in more than one
     * chapter is dropped (and counted), never guessed; each kept duty's quote is the exact sentence that sets it.
     */
    public StoreReport storeWithReport(Document d, Simplifier.Answer a) {
        d.aiAt = Instant.now();
        // The column holds 60 characters, and a custom model's name can be longer.
        d.aiModel = a.model() == null || a.model().length() <= 60 ? a.model() : a.model().substring(0, 60);
        String outcome = a.outcome().startsWith("Failed") ? "Failed" : a.outcome();
        d.aiStatus = outcome;
        d.aiError = outcome.equals(a.outcome()) ? null : trim(a.outcome().substring("Failed: ".length()), 300);
        if (a.result() == null) return new StoreReport(outcome, 0, 0, Map.of());

        ParagraphIndex index = ParagraphIndex.of(d);
        boolean hasIntro = d.preamble != null && !d.preamble.isBlank();
        // Every paragraph by number, an editor's "In short" ones too: a duty may cite one, though it can't quote it.
        Map<String, Paragraph> byNo = new HashMap<>();
        for (Chapter c : d.chapters) for (Paragraph p : c.paragraphs) byNo.putIfAbsent(ParagraphIndex.key(p.no), p);

        AiResult r = a.result();
        List<String> summary = new ArrayList<>();
        List<List<String>> citations = new ArrayList<>();
        for (AiResult.SummaryLine line : Optional.ofNullable(r.summary()).orElse(List.of())) {
            if (line == null || line.text() == null || line.text().isBlank() || summary.size() >= 8) continue;
            summary.add(trim(line.text().strip(), 500));
            citations.add(cited(line.paragraphs(), index, byNo, hasIntro).labels());
        }
        if (!summary.isEmpty()) { d.summary = summary; d.summaryCitations = citations; d.summaryKind = "ai"; }
        d.aiChanges = r.whatChanged() == null || r.whatChanged().isBlank() ? null : trim(r.whatChanged().strip(), 1000);

        ArrayNode pen = json.createArrayNode();
        for (AiResult.Consequence c : Optional.ofNullable(r.penalties()).orElse(List.of())) {
            List<String> paras = cited(c.paragraphs(), index, byNo, hasIntro).labels();
            if (c.text() == null || c.text().isBlank() || paras.isEmpty()) continue;
            ObjectNode n = pen.addObject();
            n.put("text", trim(c.text().strip(), 800));
            paras.forEach(n.putArray("paras")::add);
        }
        d.aiPenalties = pen;

        Built built = dutiesFrom(d, r, capFor(d));
        List<AiObligationSync.Duty> duties = built.duties();
        Map<String, Integer> dropped = built.dropped();
        AiObligationSync.Result synced = sync.sync(d, duties, index);
        log.info("AI obligations for {}: {} added, {} changed, {} unchanged, {} retired, {} dropped {}", d.code, synced.added(),
                synced.changed(), synced.unchanged(), synced.retired(), built.returned() - duties.size(), dropped);
        return new StoreReport(outcome, built.returned(), duties.size(), Map.copyOf(dropped));
    }

    /** The duties an answer gives that cite paragraphs in the text, each with its exact sentence, and why the others were dropped. */
    public record Built(int returned, List<AiObligationSync.Duty> duties, Map<String, Integer> dropped, List<AiResult.Duty> keptRaw) {
        public Built(int returned, List<AiObligationSync.Duty> duties, Map<String, Integer> dropped) {
            this(returned, duties, dropped, List.of());
        }
    }

    /**
     * Reads the answer's duties against the document's text, as {@link #storeWithReport} stores them and a shadow run
     * writes them: a duty with no title, no paragraph found in the text, a paragraph number used in more than one
     * chapter, or past the limit is dropped and counted. Changes nothing.
     */
    public static Built dutiesFrom(Document d, AiResult r) {
        return dutiesFrom(d, r, MAX_OBLIGATIONS);
    }

    /** {@link #dutiesFrom(Document, AiResult)} keeping at most {@code cap} duties. */
    public static Built dutiesFrom(Document d, AiResult r, int cap) {
        ParagraphIndex index = ParagraphIndex.of(d);
        boolean hasIntro = d.preamble != null && !d.preamble.isBlank();
        Map<String, Paragraph> byNo = new HashMap<>();
        for (Chapter c : d.chapters) for (Paragraph p : c.paragraphs) byNo.putIfAbsent(ParagraphIndex.key(p.no), p);
        List<AiResult.Duty> returned = Optional.ofNullable(r.obligations()).orElse(List.of());
        Map<String, Integer> dropped = new TreeMap<>();
        List<AiObligationSync.Duty> duties = new ArrayList<>();
        List<AiResult.Duty> kept = new ArrayList<>();
        for (AiResult.Duty duty : returned) {
            if (duty == null) { dropped.merge(DROP_NO_TITLE, 1, Integer::sum); continue; }
            Cited cited = cited(duty.paragraphs(), index, byNo, hasIntro);
            String why = duty.title() == null || duty.title().isBlank() ? DROP_NO_TITLE
                    : cited.ambiguous() ? DROP_AMBIGUOUS
                    : cited.labels().isEmpty() ? DROP_NO_PARAGRAPH
                    : duties.size() >= cap ? DROP_OVER_LIMIT : null;
            if (why != null) {
                dropped.merge(why, 1, Integer::sum);
                if (why.equals(DROP_AMBIGUOUS)) log.info("AI duty dropped for {}: \"{}\" {} ({})", d.code, duty.title(), why, duty.paragraphs());
                continue;
            }
            String title = trim(duty.title().strip(), 400);
            String plain = duty.plain() == null ? null : duty.plain().strip();
            String para = trim(String.join(", ", cited.labels()), 60);
            // The quote is placed with the clauses the duty cites, so it is picked from that clause and its address names it.
            QuoteAnchor.Anchor anchor = QuoteAnchor.anchor(List.of(index), String.join(", ", cited.withClauses()), null,
                    blankToNull(duty.quote()), title, plain);
            String quote = anchor.placed() && anchor.quote() != null ? anchor.quote() : wholeParagraph(index, byNo, cited.labels().get(0), d);
            duties.add(new AiObligationSync.Duty(title, plain, para, quote,
                    duty.due() == null || duty.due().isBlank() ? null : duty.due().strip(), duty.dutyType(), duty.functions(),
                    anchor.placed() ? anchor : null, duty.bearer()));
            kept.add(duty);
        }
        return new Built(returned.size(), duties, dropped, List.copyOf(kept));
    }

    /** The paragraphs a duty or sentence cites, as labels found in the text; {@code ambiguous} when one fits several chapters. */
    /**
     * {@code withClauses}: the same labels with the clause each citation named ("IV/2(1)(b)", "5.1 proviso"), for placing
     * the quote; the clause is kept only when the paragraph's text has it.
     */
    record Cited(List<String> labels, boolean ambiguous, List<String> withClauses) {
        Cited(List<String> labels, boolean ambiguous) { this(labels, ambiguous, labels); }
    }

    static Cited cited(List<String> paras, ParagraphIndex index, Map<String, Paragraph> byNo, boolean hasIntro) {
        List<String> ok = new ArrayList<>();
        List<String> withClauses = new ArrayList<>();
        boolean ambiguous = false;
        for (String p : Optional.ofNullable(paras).orElse(List.of())) {
            if (p == null) continue;
            for (ParagraphIndex.Resolution r : index.resolveAll(p)) {
                if (r.status() == ParagraphIndex.Status.AMBIGUOUS) ambiguous = true;
                String k = ParagraphIndex.key(r.cited());
                String label = r.status() == ParagraphIndex.Status.FOUND ? r.label()
                        : k.equals("intro") ? (hasIntro ? "Intro" : null)
                        : r.status() == ParagraphIndex.Status.NOT_FOUND && byNo.containsKey(k) ? byNo.get(k).no : null;
                if (label != null && !ok.contains(label)) ok.add(label);
                if (label == null) continue;
                String clause = r.status() == ParagraphIndex.Status.FOUND && r.clause() != null && !r.paragraphs().isEmpty()
                        && com.eqomply.rbisimplify.obligation.ClauseSpans.find(
                                com.eqomply.rbisimplify.obligation.ClauseSpans.of(r.paragraphs().get(0).body()), r.clause()) != null
                        ? label + com.eqomply.rbisimplify.obligation.ClauseSpans.suffix(r.clause()) : label;
                if (!withClauses.contains(clause)) withClauses.add(clause);
            }
        }
        return new Cited(ok, ambiguous, withClauses);
    }

    /**
     * The cited paragraph's whole text, as quotes were before the exact sentence: only when no sentence could be placed,
     * such as for a paragraph that holds an editor's summary rather than RBI's words (its quote is then never shown).
     */
    private static String wholeParagraph(ParagraphIndex index, Map<String, Paragraph> byNo, String label, Document d) {
        ParagraphIndex.Resolution r = index.resolve(label);
        String body;
        if (r.found() && !r.paragraphs().isEmpty()) body = Objects.toString(r.paragraphs().get(0).body(), "");
        else if ("intro".equals(ParagraphIndex.key(label))) body = Objects.toString(d.preamble, "");
        else {
            // A label such as "IV/2" is never a key of byNo; an editor's "In short" paragraph is found by its bare number.
            Paragraph p = byNo.get(ParagraphIndex.key(label));
            body = p == null ? "" : Objects.toString(p.body, "");
        }
        return body.isBlank() ? null : trim(body.strip(), 1500);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    private static List<String> clean(List<String> lines, int max, int len) {
        List<String> out = new ArrayList<>();
        for (String l : Optional.ofNullable(lines).orElse(List.of())) {
            if (l != null && !l.isBlank() && out.size() < max) out.add(trim(l.strip(), len));
        }
        return out;
    }

    private static String trim(String s, int max) {
        if (s == null || s.length() <= max) return s;
        int cut = s.lastIndexOf(' ', max - 2);
        return s.substring(0, cut > max / 2 ? cut : max - 2) + " …";
    }
}
