package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.ai.AiSimplifyService;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.obligation.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The duty sentences of each document ({@link DutySentenceScanner}) and what settles them: a duty that covers the
 * sentence, an editor's added duty, or a reason it sets no duty. A document with an open sentence is "extraction
 * incomplete": the trust gate counts it and the weekly email leaves it out. Scanned by the job
 * {@code scan-duty-sentences}, after each live AI reading, and whenever an editor opens the list.
 */
@Service
public class DutySentences implements AiSimplifyService.AfterReading {
    public static final String OPEN = "open", ADDED = "added", COVERED = "covered", NO_DUTY = "no_duty";
    static final String RULES = "rules";
    static final int MAX_NOTE = 1000;
    /** The advisory lock class of a document's scan. */
    static final int SCAN_LOCK = 6402;

    /** Why a sentence sets no duty, as editors pick it. */
    public enum NoDutyReason {
        EXPLAINS_ONLY("explains_only", "It explains, defines or gives background"),
        NOT_ENTITY_DUTY("not_entity_duty", "Someone else's duty (RBI, a customer, an auditor)"),
        REPEATS_ANOTHER("repeats_another", "It repeats a duty set elsewhere"),
        WITHDRAWN_RULE("withdrawn_rule", "The rule is withdrawn"),
        OTHER("other", "Other (note required)");

        public final String code, label;
        NoDutyReason(String code, String label) { this.code = code; this.label = label; }

        static NoDutyReason of(String code) {
            for (NoDutyReason r : values()) if (r.code.equals(code)) return r;
            throw new IllegalArgumentException("Unknown reason " + code + ". Use one of: explains_only, not_entity_duty, repeats_another, withdrawn_rule, other.");
        }

        static String labelOf(String code) {
            for (NoDutyReason r : values()) if (r.code.equals(code)) return r.label;
            return null;
        }
    }

    /**
     * One duty sentence as the completeness page shows it. {@code para}: the paragraph's label, as a citation names it;
     * {@code address}: as readers see it ("Para 5.1", "Ch IV, 2"), or the label; {@code start}/{@code end}: offsets
     * into the paragraph's stored text ({@code source} paragraph) or into a duty's stored quote (stored_quote).
     */
    public record View(long id, String para, String address, String source, int start, int end, String sentence, String disposition,
                       String obligationCode, String reasonCode, String reasonLabel, String note, String bearer, String bearerLabel,
                       String decidedBy, Instant decidedAt) {}

    /**
     * GET .../duty-sentences. {@code total}: the entity's duty sentences; {@code matched}: those settled (covered, added or
     * no duty); {@code notEntity}: sentences set aside as another bearer's; {@code counts}: by disposition.
     */
    public record Page(String document, List<View> items, int matched, int total, int notEntity, boolean incomplete,
                       Map<String, Integer> counts) {}

    /** POST .../duty-sentences/{id}/disposition. For "added" without {@code obligationCode}, the duty to add ({@code title} at least). */
    public record DispositionRequest(String disposition, String obligationCode, String reasonCode, String note, String title,
                                     String plain, String dueText, String dutyType, List<String> functions) {}

    /** One scan of one document. */
    public record Scan(int sentences, int open, int covered, int added, int noDuty, int notEntity) {
        static final Scan NONE = new Scan(0, 0, 0, 0, 0, 0);

        Scan plus(Scan o) {
            return new Scan(sentences + o.sentences, open + o.open, covered + o.covered, added + o.added, noDuty + o.noDuty, notEntity + o.notEntity);
        }
    }

    /** A scan of many documents. */
    public record Report(Instant ranAt, int documents, int documentsWithSentences, int documentsIncomplete, Scan totals, List<String> notFound) {}

    private final JdbcTemplate jdbc;
    private final DocumentRepository documents;
    private final ObligationRepository obligations;
    private final ReviewVerdicts verdicts;
    private final AuditLogRepository auditLog;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean();

    public DutySentences(JdbcTemplate jdbc, DocumentRepository documents, ObligationRepository obligations, ReviewVerdicts verdicts,
                         AuditLogRepository auditLog, TransactionTemplate tx, ObjectMapper json, Clock clock) {
        this.jdbc = jdbc; this.documents = documents; this.obligations = obligations; this.verdicts = verdicts;
        this.auditLog = auditLog; this.tx = tx; this.json = json; this.clock = clock;
    }

    @Override
    public void afterReading(long documentId) {
        tx.executeWithoutResult(s -> documents.findById(documentId).ifPresent(this::scan));
    }

    private static final Logger log = LoggerFactory.getLogger(DutySentences.class);

    /**
     * After an editor's verdict commits, the document is scanned again, so a sentence whose covering duty was retired
     * opens again for the trust gate and the weekly email without anyone opening the page. Its own transaction: the
     * verdict's has ended. Never fails the verdict.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onDutiesChanged(DutiesChanged e) {
        try {
            TransactionTemplate fresh = new TransactionTemplate(tx.getTransactionManager());
            fresh.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            fresh.executeWithoutResult(s -> documents.findById(e.documentId()).ifPresent(this::scan));
        } catch (RuntimeException ex) {
            log.warn("Scanning duty sentences of document {} after a verdict: {}", e.documentId(), ex.toString());
        }
    }

    /** Scans the named documents, or every document that has stored text or quotes; null when a scan is already going. */
    public Report scanAll(List<String> codes) {
        if (!running.compareAndSet(false, true)) return null;
        try {
            List<Long> ids = new ArrayList<>();
            List<String> notFound = new ArrayList<>();
            if (codes == null || codes.isEmpty()) {
                ids.addAll(jdbc.queryForList("""
                        select d.id from document d
                         where exists (select 1 from paragraph p where p.document_id = d.id)
                            or exists (select 1 from obligation o where o.document_id = d.id and o.quote is not null and o.retired_at is null)
                            or exists (select 1 from duty_sentence s where s.document_id = d.id)
                         order by d.id""", Long.class));
            } else {
                for (String c : codes) documents.findByCode(c.strip()).ifPresentOrElse(d -> ids.add(d.id), () -> notFound.add(c));
            }
            Scan totals = Scan.NONE;
            int withSentences = 0, incomplete = 0;
            for (Long id : ids) {
                Scan s = tx.execute(t -> scan(documents.findById(id).orElseThrow()));
                if (s == null) continue;
                totals = totals.plus(s);
                if (s.sentences() > 0) withSentences++;
                if (s.open() > 0) incomplete++;
            }
            return new Report(clock.instant(), ids.size(), withSentences, incomplete, totals, notFound);
        } finally {
            running.set(false);
        }
    }

    /** Stored row, as read for an update. */
    private record Row(long id, String para, String sha, String disposition, String obligationCode, String decidedBy) {}

    /**
     * Finds the document's duty sentences again and settles what the rules can: covered by a live duty, or set aside as
     * not the entity's duty. An editor's decision stays while its sentence is in the text, unless it names a duty that
     * is no longer live. Sentences no longer in the text are removed. Call inside a transaction.
     */
    Scan scan(Document d) {
        // One scan of a document at a time (the job, an AI reading, a verdict and the page may all ask at once).
        jdbc.query("select pg_advisory_xact_lock(?, ?)", rs -> { }, SCAN_LOCK, d.id.intValue());
        ParagraphIndex index = ParagraphIndex.of(d);
        List<Obligation> live = obligations.findByDocumentOrderBySortOrder(d).stream().filter(o -> !o.retired()).toList();
        Set<String> liveCodes = new HashSet<>();
        live.forEach(o -> liveCodes.add(o.code));
        List<DutySentenceScanner.Source> sources = new ArrayList<>();
        List<DutySentenceScanner.Duty> duties = new ArrayList<>();
        if (!index.isEmpty()) {
            for (ParagraphIndex.Para p : index.paragraphsAndPreamble()) {
                String label = index.label(p);
                if (label == null) continue;
                sources.add(new DutySentenceScanner.Source(label, cut(index.address(p, ""), Obligation.ADDRESS_MAX),
                        DutySentenceScanner.SOURCE_PARAGRAPH, p.body(), null));
            }
            for (Obligation o : live) duties.add(duty(o, labels(index, o.para)));
        } else {
            Set<String> quoted = new HashSet<>();
            for (Obligation o : live) {
                Set<String> keys = keys(o.para);
                duties.add(duty(o, keys));
                if (o.quote == null || o.quote.isBlank() || keys.isEmpty() || !quoted.add(firstKey(o.para) + "|" + QuoteSpan.sha(o.quote))) continue;
                sources.add(new DutySentenceScanner.Source(firstKey(o.para), cut(o.address, Obligation.ADDRESS_MAX),
                        DutySentenceScanner.SOURCE_STORED_QUOTE, o.quote, o.code));
            }
        }
        List<DutySentenceScanner.Found> found = DutySentenceScanner.scan(sources, duties);

        Map<String, Row> existing = new HashMap<>();
        jdbc.query("select id, para, sha, disposition, obligation_code, decided_by from duty_sentence where document_id = ?",
                rs -> { Row r = new Row(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6));
                    existing.put(r.para() + "|" + r.sha(), r); }, d.id);
        Instant now = clock.instant();
        int open = 0, covered = 0, added = 0, noDuty = 0, notEntity = 0;
        Set<String> seen = new HashSet<>();
        for (DutySentenceScanner.Found f : found) {
            String para = cut(f.para(), 60);
            String key = para + "|" + f.sha();
            if (!seen.add(key)) continue;
            Row r = existing.get(key);
            boolean editorStands = r != null && r.decidedBy() != null && !RULES.equals(r.decidedBy()) && !OPEN.equals(r.disposition())
                    && (r.obligationCode() == null || liveCodes.contains(r.obligationCode()));
            String disposition, code, reason, by;
            if (editorStands) {
                disposition = r.disposition(); code = r.obligationCode(); reason = null; by = null;
            } else if (f.coveredBy() != null) {
                disposition = COVERED; code = f.coveredBy(); reason = null; by = RULES;
            } else if (!BearerRules.ENTITY.equals(f.bearer())) {
                disposition = NO_DUTY; code = null; reason = NoDutyReason.NOT_ENTITY_DUTY.code; by = RULES;
            } else {
                disposition = OPEN; code = null; reason = null; by = null;
            }
            if (r == null) {
                jdbc.update("""
                        insert into duty_sentence (document_id, para, address, source, start_pos, end_pos, sentence, sha, bearer, disposition,
                                                   obligation_code, reason_code, decided_by, decided_at, scanned_at)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        on conflict (document_id, para, sha) do nothing""",
                        d.id, para, f.address(), f.kind(), f.start(), f.end(), f.sentence(), f.sha(), f.bearer(), disposition, code, reason,
                        by, by == null ? null : Timestamp.from(now), Timestamp.from(now));
            } else if (editorStands) {
                jdbc.update("update duty_sentence set address = ?, source = ?, start_pos = ?, end_pos = ?, bearer = ?, scanned_at = ? where id = ?",
                        f.address(), f.kind(), f.start(), f.end(), f.bearer(), Timestamp.from(now), r.id());
            } else {
                jdbc.update("""
                        update duty_sentence set address = ?, source = ?, start_pos = ?, end_pos = ?, bearer = ?, disposition = ?,
                               obligation_code = ?, reason_code = ?, note = null, decided_by = ?,
                               decided_at = ?, scanned_at = ? where id = ?""",
                        f.address(), f.kind(), f.start(), f.end(), f.bearer(), disposition, code, reason, by,
                        by == null ? null : Timestamp.from(now), Timestamp.from(now), r.id());
            }
            switch (disposition) {
                case OPEN -> open++;
                case COVERED -> covered++;
                case ADDED -> added++;
                default -> { if (!BearerRules.ENTITY.equals(f.bearer()) && reason != null) notEntity++; else noDuty++; }
            }
        }
        List<Long> gone = existing.entrySet().stream().filter(e -> !seen.contains(e.getKey())).map(e -> e.getValue().id()).toList();
        for (Long id : gone) jdbc.update("delete from duty_sentence where id = ?", id);
        return new Scan(seen.size(), open, covered, added, noDuty, notEntity);
    }

    /** GET .../duty-sentences: scanned afresh, then listed in paragraph order; {@code state} "open" for open ones only. */
    public Page list(String documentCode, String state) {
        Document d0 = documents.findByCode(documentCode).orElseThrow(() -> new NotFoundException("Document " + documentCode));
        long docId = d0.id;
        tx.executeWithoutResult(s -> scan(documents.findById(docId).orElseThrow()));
        List<View> all = views(docId, null);
        int total = 0, matched = 0, notEntity = 0;
        Map<String, Integer> counts = new TreeMap<>();
        for (View v : all) {
            counts.merge(v.disposition(), 1, Integer::sum);
            if (!BearerRules.ENTITY.equals(v.bearer())) { notEntity++; continue; }
            total++;
            if (!OPEN.equals(v.disposition())) matched++;
        }
        boolean incomplete = all.stream().anyMatch(v -> OPEN.equals(v.disposition()));
        List<View> items = state == null || state.isBlank() || "all".equals(state) ? all
                : all.stream().filter(v -> v.disposition().equals(state.strip())).toList();
        return new Page(documentCode, items, matched, total, notEntity, incomplete, counts);
    }

    /** Settles one sentence. "added" without an obligation code adds the duty first, with the sentence as its exact quote. */
    public View decide(String documentCode, long id, DispositionRequest req, String actor) {
        if (req == null || req.disposition() == null || req.disposition().isBlank())
            throw new IllegalArgumentException("Say how this sentence is settled: added, covered, no_duty or open.");
        String disposition = req.disposition().strip();
        String result = tx.execute(s -> {
            Document d = documents.findByCode(documentCode).orElseThrow(() -> new NotFoundException("Document " + documentCode));
            Map<String, Object> row = jdbc.queryForList("select id, para, sentence, source from duty_sentence where id = ? and document_id = ?",
                    id, d.id).stream().findFirst().orElseThrow(() -> new NotFoundException("Duty sentence " + id + " of " + documentCode));
            String note = note(req.note());
            String code = null, reason = null;
            switch (disposition) {
                case ADDED -> {
                    if (req.obligationCode() != null && !req.obligationCode().isBlank()) code = liveDuty(d, req.obligationCode().strip());
                    else {
                        if (req.title() == null || req.title().isBlank())
                            throw new IllegalArgumentException("Give the new duty a title, or send the code of the duty you added (obligationCode).");
                        code = verdicts.add(documentCode, new ReviewVerdicts.NewDuty(req.title(), req.plain(), req.dueText(), (String) row.get("para"),
                                (String) row.get("sentence"), req.dutyType(), req.functions(), null,
                                "Added from a possible missed duty."), actor).code();
                    }
                }
                case COVERED -> {
                    if (req.obligationCode() == null || req.obligationCode().isBlank())
                        throw new IllegalArgumentException("Pick the duty that covers this sentence (obligationCode).");
                    code = liveDuty(d, req.obligationCode().strip());
                }
                case NO_DUTY -> {
                    if (req.reasonCode() == null || req.reasonCode().isBlank())
                        throw new IllegalArgumentException("Say why it sets no duty (reasonCode).");
                    NoDutyReason r = NoDutyReason.of(req.reasonCode().strip());
                    if (r == NoDutyReason.OTHER && note == null) throw new IllegalArgumentException("Say what the reason is in the note.");
                    reason = r.code;
                }
                case OPEN -> { }
                default -> throw new IllegalArgumentException("Unknown disposition " + disposition + ". Use added, covered, no_duty or open.");
            }
            boolean reopened = OPEN.equals(disposition);
            jdbc.update("""
                    update duty_sentence set disposition = ?, obligation_code = ?, reason_code = ?, note = ?, decided_by = ?, decided_at = ?
                     where id = ?""", disposition, code, reason, note, reopened ? null : actor, reopened ? null : Timestamp.from(clock.instant()), id);
            ObjectNode detail = json.createObjectNode().put("document", documentCode).put("disposition", disposition)
                    .put("sentence", cut((String) row.get("sentence"), 300));
            if (code != null) detail.put("obligation", code);
            if (reason != null) detail.put("reason", reason);
            auditLog.save(AuditLog.of(actor, "duty_sentence_" + disposition, "duty_sentence", String.valueOf(id), detail));
            return documentCode;
        });
        long docId = documents.findByCode(result).orElseThrow().id;
        return views(docId, id).get(0);
    }

    /** Codes of documents with at least one open duty sentence. */
    public Set<String> incompleteDocumentCodes() {
        return new HashSet<>(jdbc.queryForList("""
                select distinct d.code from duty_sentence s join document d on d.id = s.document_id where s.disposition = 'open'""", String.class));
    }

    private String liveDuty(Document d, String code) {
        Obligation o = obligations.findByCode(code).orElseThrow(() -> new IllegalArgumentException("No duty " + code + "."));
        if (!Objects.equals(o.document.id, d.id)) throw new IllegalArgumentException(code + " is a duty of another document.");
        if (o.retired()) throw new IllegalArgumentException(code + " is retired.");
        return o.code;
    }

    private List<View> views(long documentId, Long id) {
        return jdbc.query("""
                select id, para, address, source, start_pos, end_pos, sentence, disposition, obligation_code, reason_code, note, bearer,
                       decided_by, decided_at
                  from duty_sentence where document_id = ? and (?::bigint is null or id = ?)
                 order by source, id""", (rs, n) -> {
            Timestamp at = rs.getTimestamp("decided_at");
            String reason = rs.getString("reason_code");
            String address = rs.getString("address");
            return new View(rs.getLong("id"), rs.getString("para"), address != null ? address : rs.getString("para"), rs.getString("source"),
                    rs.getInt("start_pos"), rs.getInt("end_pos"), rs.getString("sentence"), rs.getString("disposition"),
                    rs.getString("obligation_code"), reason, NoDutyReason.labelOf(reason), rs.getString("note"), rs.getString("bearer"),
                    BearerRules.label(rs.getString("bearer")), rs.getString("decided_by"), at == null ? null : at.toInstant());
        }, documentId, id, id);
    }

    private static DutySentenceScanner.Duty duty(Obligation o, Set<String> paras) {
        return new DutySentenceScanner.Duty(o.code, paras, o.quotePara, o.quoteStart, o.quoteEnd, o.quoteAnchor, o.title, o.plain);
    }

    /** The labels of the paragraphs a citation names (every paragraph of a whole chapter). */
    private static Set<String> labels(ParagraphIndex index, String citation) {
        Set<String> out = new HashSet<>();
        for (ParagraphIndex.Resolution r : index.resolveAll(citation)) {
            if (r.status() == ParagraphIndex.Status.FOUND || r.status() == ParagraphIndex.Status.INTRO) {
                if (r.label() != null) out.add(r.label());
            } else if (r.status() == ParagraphIndex.Status.CHAPTER || r.status() == ParagraphIndex.Status.AMBIGUOUS) {
                for (ParagraphIndex.Para p : r.paragraphs()) { String l = index.label(p); if (l != null) out.add(l); }
            }
        }
        return out;
    }

    /** Without stored text: each part of a citation as a paragraph key ("Para 5." and "5" alike). */
    private static Set<String> keys(String citation) {
        Set<String> out = new LinkedHashSet<>();
        if (citation == null) return out;
        for (String part : citation.split("[,;]")) {
            String k = ParagraphIndex.key(part.replaceAll("\\(para[^)]*\\)", ""));
            if (!k.isEmpty()) out.add(k);
        }
        return out;
    }

    private static String firstKey(String citation) {
        Set<String> k = keys(citation);
        return k.isEmpty() ? "" : k.iterator().next();
    }

    static String note(String note) {
        if (note == null || note.isBlank()) return null;
        String n = note.strip();
        if (n.length() > MAX_NOTE) throw new IllegalArgumentException("Keep the note under 1000 characters.");
        return n;
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
