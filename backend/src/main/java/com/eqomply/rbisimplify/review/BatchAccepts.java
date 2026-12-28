package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.common.ConflictException;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.obligation.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.*;

/**
 * Accepting up to 10 clean lines of one document at once ({@link BatchRules}): one accept row each with the batch's id,
 * and one in five lines sampled for the blind audit, where an error reopens the whole batch.
 */
@Service
public class BatchAccepts {
    static final String NOTE = "One in five batch-accepted lines is audited by another editor. An audit error reopens the whole batch.";

    private final DocumentRepository documents;
    private final ObligationRepository obligations;
    private final ReviewRecorder recorder;
    private final ReviewAudits audits;
    private final ObligationChangeLog changeLog;
    private final AuditLogRepository auditLog;
    private final ObjectMapper json;
    private final Clock clock;

    public BatchAccepts(DocumentRepository documents, ObligationRepository obligations, ReviewRecorder recorder, ReviewAudits audits,
                        ObligationChangeLog changeLog, AuditLogRepository auditLog, ObjectMapper json, Clock clock) {
        this.documents = documents; this.obligations = obligations; this.recorder = recorder; this.audits = audits;
        this.changeLog = changeLog; this.auditLog = auditLog; this.json = json; this.clock = clock;
    }

    /** Whether batch accept is on, and the document's lines that may be accepted together now, in its order. */
    public record Eligibility(boolean enabled, String reason, List<String> eligible, int max, String note) {}

    public record Done(String batchId, List<String> accepted, int sampledForAudit, String message) {}

    @Transactional(readOnly = true)
    public Eligibility eligibility(String documentCode) {
        Document d = documents.findByCode(documentCode).orElseThrow(() -> new NotFoundException("Document " + documentCode));
        String off = offBecause();
        List<String> eligible = obligations.findByDocumentOrderBySortOrder(d).stream()
                .filter(o -> o.dueKind != DueKind.TAKES_EFFECT && BatchRules.refusal(o) == null).map(o -> o.code).toList();
        return new Eligibility(off == null, off, eligible, BatchRules.MAX, NOTE);
    }

    private String offBecause() {
        int[] a = audits.batchAudits30();
        return BatchRules.offBecause(a[0], a[1]);
    }

    /**
     * Accepts every line or none.
     *
     * @throws IllegalArgumentException naming each line that can't be batch accepted, and why
     * @throws ConflictException while batch accept is off
     */
    @Transactional
    public Done accept(String documentCode, List<String> codes, String actor) {
        Document d = documents.findByCode(documentCode).orElseThrow(() -> new NotFoundException("Document " + documentCode));
        String off = offBecause();
        if (off != null) throw new ConflictException(off);
        List<String> wanted = codes == null ? List.of() : new ArrayList<>(new LinkedHashSet<>(codes));
        if (wanted.isEmpty()) throw new IllegalArgumentException("Name 1 to 10 lines to accept (codes).");
        if (wanted.size() > BatchRules.MAX) throw new IllegalArgumentException("Accept at most 10 lines at once.");
        List<Obligation> lines = new ArrayList<>();
        List<String> refused = new ArrayList<>();
        for (String c : wanted) {
            Optional<Obligation> o = obligations.findByCode(c);
            if (o.isEmpty() || !Objects.equals(o.get().document.id, d.id)) { refused.add(c + " (not in this document)"); continue; }
            String why = BatchRules.refusal(o.get());
            if (why != null) refused.add(c + " (" + why + ")");
            else lines.add(o.get());
        }
        if (!refused.isEmpty()) throw new IllegalArgumentException("These lines can't be batch accepted: " + String.join(", ", refused) + ".");
        String batchId = "b-" + UUID.randomUUID();
        Instant now = clock.instant();
        ParagraphIndex index = ParagraphIndex.of(d);
        Map<Obligation, ObligationReview> rows = new LinkedHashMap<>();
        for (Obligation o : lines) {
            o.markReviewed(true, actor, now);
            o.reopenedReason = null;
            audits.cancelOpen(o.code);
            rows.put(o, recorder.record(o, index, Verdict.ACCEPT, null, "Accepted in a batch.", actor, Map.of(), List.of(), batchId));
            changeLog.reviewed(o, actor, true);
        }
        int sampled = audits.sampleBatch(rows, batchId);
        ObjectNode detail = json.createObjectNode().put("document", d.code).put("batch", batchId);
        lines.forEach(o -> detail.withArray("codes").add(o.code));
        auditLog.save(AuditLog.of(actor, "batch_accept", "document", d.code, detail));
        List<String> accepted = lines.stream().map(o -> o.code).toList();
        return new Done(batchId, accepted, sampled, accepted.size() + (accepted.size() == 1 ? " line" : " lines")
                + " accepted. One in five goes to a blind audit.");
    }
}
