package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.document.Chapter;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.document.Paragraph;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.ObligationRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Simplifies each RBI document with AI once its full text is in the database: a plain summary, what it changes,
 * the obligations it sets and the penalties it states, using whichever provider {@link AiConfig} picked. Every
 * obligation and penalty must point to a paragraph that exists in the text, or it is dropped; each obligation carries that paragraph's own RBI wording beside the plain one.
 * Documents an editor already wrote up are left alone.
 */
@Service
public class AiSimplifyService {
    private static final Logger log = LoggerFactory.getLogger(AiSimplifyService.class);
    static final String SOURCE = "ai";
    static final Set<String> PRIORITIES = Set.of("High", "Medium", "Low");

    static final String SYSTEM = """
            You simplify Reserve Bank of India documents (Master Directions, master circulars, circulars, amendments and \
            notifications) for compliance officers at Indian banks, NBFCs and other regulated entities.

            Work only from the document text you are given. Write plain English that someone who is not a lawyer understands. \
            Keep RBI's numbers, dates, amounts and section names exactly as written. Never add a fact, date, amount, duty or \
            penalty the text does not state, and never guess who the document covers. When the text is unclear, leave the \
            point out rather than guess.

            The text is split into paragraphs labelled [Para N]. When you cite paragraphs, use the N exactly as it appears in \
            those labels. Every obligation and penalty must cite at least one paragraph that says it.

            Penalties: list only what this text itself says happens on non-compliance, for example a penalty under a named \
            section of the Banking Regulation Act or the RBI Act. If the text says nothing about consequences, return an \
            empty list.""";

    private final DocumentRepository documents;
    private final ObligationRepository obligations;
    private final Simplifier simplifier;
    private final AiProperties props;
    private final TransactionTemplate tx;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json = new ObjectMapper();
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile Map<String, Object> lastRun = Map.of();

    public AiSimplifyService(DocumentRepository documents, ObligationRepository obligations, Simplifier simplifier,
                             AiProperties props, TransactionTemplate tx, JdbcTemplate jdbc) {
        this.documents = documents; this.obligations = obligations; this.simplifier = simplifier;
        this.props = props; this.tx = tx; this.jdbc = jdbc;
    }

    @Scheduled(cron = "${app.ai.cron:0 30 3 * * *}", zone = "Asia/Kolkata")
    public void scheduled() {
        if (props.isEnabled() && simplifier.available()) run(props.getMaxDocumentsPerRun());
    }

    /** Starts a run in the background unless one is going or no API key is set. */
    public boolean startInBackground() {
        if (running.get() || !simplifier.available()) return false;
        Thread.ofVirtual().name("ai-simplify").start(() -> run(props.getMaxDocumentsPerRun()));
        return true;
    }

    public Map<String, Object> run(int limit) {
        if (!running.compareAndSet(false, true)) return Map.of("skipped", "a run is already going");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("startedAt", Instant.now().toString());
        Map<String, Integer> outcomes = new TreeMap<>();
        long in = 0, out = 0;
        int failedInARow = 0;
        try {
            for (Long id : documents.findIdsToSimplify(PageRequest.of(0, limit))) {
                Simplifier.Answer a;
                String prompt = tx.execute(s -> prompt(documents.findById(id).orElseThrow()));
                if (prompt == null) {
                    a = new Simplifier.Answer(null, "Skipped", null, 0, 0);
                } else if (prompt.length() > props.getMaxInputChars()) {
                    a = new Simplifier.Answer(null, "Too long", null, 0, 0);
                } else {
                    try {
                        a = simplifier.simplify(SYSTEM, prompt);
                    } catch (RuntimeException e) {
                        log.warn("AI simplification failed for document {}: {}", id, e.toString());
                        a = new Simplifier.Answer(null, "Failed: " + e.getClass().getSimpleName() + " " + Objects.toString(e.getMessage(), ""), simplifier.model(), 0, 0);
                    }
                }
                Simplifier.Answer answer = a;
                String outcome = tx.execute(s -> store(documents.findById(id).orElseThrow(), answer));
                outcomes.merge(outcome, 1, Integer::sum);
                in += a.inputTokens(); out += a.outputTokens();
                failedInARow = "Failed".equals(outcome) ? failedInARow + 1 : 0;
                if (failedInARow >= 5) { result.put("stoppedEarly", "5 documents failed in a row"); break; }
            }
        } catch (Exception e) {
            log.warn("AI simplification stopped: {}", e.toString());
            result.put("error", Objects.toString(e.getMessage(), e.getClass().getSimpleName()));
        } finally {
            result.put("outcomes", outcomes);
            result.put("inputTokens", in);
            result.put("outputTokens", out);
            result.put("finishedAt", Instant.now().toString());
            lastRun = result;
            running.set(false);
        }
        return result;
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
        for (Chapter c : d.chapters) {
            if (c.name != null && !c.name.isBlank()) b.append("## ").append(c.name).append("\n\n");
            for (Paragraph p : c.paragraphs) {
                b.append("[Para ").append(p.no).append("]");
                if (p.heading != null && !p.heading.isBlank()) b.append(' ').append(p.heading);
                b.append('\n').append(Objects.toString(p.body, "").strip()).append("\n\n");
                paras++;
            }
        }
        if (paras == 0) return null;
        b.append("</document_text>\n\nSimplify this document.");
        return b.toString();
    }

    /** Saves an answer, keeping only obligations and penalties that cite paragraphs found in the text. */
    String store(Document d, Simplifier.Answer a) {
        d.aiAt = Instant.now();
        // The column holds 60 characters, and a custom model's name can be longer.
        d.aiModel = a.model() == null || a.model().length() <= 60 ? a.model() : a.model().substring(0, 60);
        String outcome = a.outcome().startsWith("Failed") ? "Failed" : a.outcome();
        d.aiStatus = outcome;
        d.aiError = outcome.equals(a.outcome()) ? null : trim(a.outcome().substring("Failed: ".length()), 300);
        if (a.result() == null) return outcome;

        Map<String, Paragraph> byNo = new HashMap<>();
        for (Chapter c : d.chapters) for (Paragraph p : c.paragraphs) byNo.putIfAbsent(norm(p.no), p);
        boolean hasIntro = d.preamble != null && !d.preamble.isBlank();

        AiResult r = a.result();
        List<String> summary = clean(r.summary(), 8, 500);
        if (!summary.isEmpty()) { d.summary = new ArrayList<>(summary); d.summaryKind = "ai"; }
        d.aiChanges = r.whatChanged() == null || r.whatChanged().isBlank() ? null : trim(r.whatChanged().strip(), 1000);

        ArrayNode pen = json.createArrayNode();
        for (AiResult.Consequence c : Optional.ofNullable(r.penalties()).orElse(List.of())) {
            List<String> paras = cited(c.paragraphs(), byNo, hasIntro);
            if (c.text() == null || c.text().isBlank() || paras.isEmpty()) continue;
            ObjectNode n = pen.addObject();
            n.put("text", trim(c.text().strip(), 800));
            paras.forEach(n.putArray("paras")::add);
        }
        d.aiPenalties = pen;

        obligations.deleteByDocumentAndSource(d, SOURCE);
        obligations.flush();
        int n = 0;
        for (AiResult.Duty duty : Optional.ofNullable(r.obligations()).orElse(List.of())) {
            List<String> paras = cited(duty.paragraphs(), byNo, hasIntro);
            if (duty.title() == null || duty.title().isBlank() || paras.isEmpty() || n >= 25) continue;
            Obligation o = new Obligation();
            o.code = trim("ai-" + d.code + "-" + (++n), 60);
            o.document = d;
            o.source = SOURCE;
            o.para = trim(String.join(", ", paras), 60);
            o.title = trim(duty.title().strip(), 400);
            o.plain = duty.plain() == null ? null : duty.plain().strip();
            Paragraph first = byNo.get(norm(paras.get(0)));
            o.quote = first != null ? trim(Objects.toString(first.body, "").strip(), 1500) : trim(d.preamble.strip(), 1500);
            o.priority = PRIORITIES.contains(duty.priority()) ? duty.priority() : "Medium";
            o.steps = duty.due() == null || duty.due().isBlank() ? new ArrayList<>() : new ArrayList<>(List.of("Due: " + duty.due().strip()));
            o.applicability = d.applicability == null ? null : d.applicability.deepCopy();
            o.sortOrder = 1000 + n;
            obligations.save(o);
        }
        return outcome;
    }

    private static List<String> cited(List<String> paras, Map<String, Paragraph> byNo, boolean hasIntro) {
        List<String> ok = new ArrayList<>();
        for (String p : Optional.ofNullable(paras).orElse(List.of())) {
            if (p == null) continue;
            String k = norm(p);
            String label = k.equals("intro") ? "Intro" : byNo.containsKey(k) ? byNo.get(k).no : null;
            if (label == null || (k.equals("intro") && !hasIntro) || ok.contains(label)) continue;
            ok.add(label);
        }
        return ok;
    }

    static String norm(String no) {
        return no == null ? "" : no.toLowerCase(Locale.ROOT).replaceFirst("^(para(graph)?\\.?\\s*)", "").replaceAll("[\\s.]+$", "").strip();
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
