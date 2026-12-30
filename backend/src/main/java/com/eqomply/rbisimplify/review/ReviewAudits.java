package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.admin.AppUserRepository;
import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.common.ConflictException;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.obligation.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * The blind audit of checked lines ({@link AuditSampler}) and what it decides: each duty type's second-check mode
 * ({@link SecondCheckPolicy}) and whether batch accept is on ({@link BatchRules}). An audit fail sends the line, or its
 * whole batch, back to the queue with a row in its history.
 */
@Service
public class ReviewAudits {
    static final Duration RECENT = Duration.ofDays(30);
    static final int MAX_PAGE = 100;
    /** The key for duties no rule or editor has sorted yet. */
    public static final String UNSORTED = "unsorted";

    private final ObligationAuditRepository audits;
    private final ObligationRepository obligations;
    private final ObligationReviewRepository reviews;
    private final ReviewRecorder recorder;
    private final AuditDice dice;
    private final AppUserRepository users;
    private final ReviewQueue queue;
    private final AuditLogRepository auditLog;
    private final ObjectMapper json;
    private final Clock clock;

    public ReviewAudits(ObligationAuditRepository audits, ObligationRepository obligations, ObligationReviewRepository reviews,
                        ReviewRecorder recorder, AuditDice dice, AppUserRepository users, ReviewQueue queue, AuditLogRepository auditLog,
                        ObjectMapper json, Clock clock) {
        this.audits = audits; this.obligations = obligations; this.reviews = reviews; this.recorder = recorder; this.dice = dice;
        this.users = users; this.queue = queue; this.auditLog = auditLog; this.json = json; this.clock = clock;
    }

    public static String typeKey(DutyType t) { return t == null ? UNSORTED : t.dbValue(); }

    /** How many editor accounts there are: with one, nobody can make a second check or an audit. */
    public long editors() { return users.count(); }

    /** Every duty type's audits, all time and the last 30 days. */
    @Transactional(readOnly = true)
    public Map<String, SecondCheckPolicy.Audits> auditsByType() {
        Map<String, int[]> all = counts(audits.doneByType(Instant.EPOCH));
        Map<String, int[]> recent = counts(audits.doneByType(clock.instant().minus(RECENT)));
        Map<String, SecondCheckPolicy.Audits> out = new LinkedHashMap<>();
        for (String k : typeKeys()) {
            int[] a = all.getOrDefault(k, new int[2]), r = recent.getOrDefault(k, new int[2]);
            out.put(k, new SecondCheckPolicy.Audits(a[0], a[1], r[0], r[1]));
        }
        return out;
    }

    public SecondCheckPolicy.Mode modeFor(DutyType t) {
        return SecondCheckPolicy.mode(auditsByType().getOrDefault(typeKey(t), SecondCheckPolicy.Audits.NONE)).mode();
    }

    /** Every duty type's key, in the enum's order, then unsorted. */
    public static List<String> typeKeys() {
        List<String> out = new ArrayList<>();
        for (DutyType t : DutyType.values()) out.add(t.dbValue());
        out.add(UNSORTED);
        return out;
    }

    private static Map<String, int[]> counts(List<Object[]> rows) {
        Map<String, int[]> out = new HashMap<>();
        for (Object[] r : rows) out.put((String) r[0], new int[]{((Number) r[1]).intValue(), r[2] == null ? 0 : ((Number) r[2]).intValue()});
        return out;
    }

    /** Batch lines audited in the last 30 days: [audited, errors]. */
    @Transactional(readOnly = true)
    public int[] batchAudits30() {
        List<Object[]> rows = audits.batchDoneSince(clock.instant().minus(RECENT));
        if (rows.isEmpty()) return new int[2];
        Object[] r = rows.get(0);
        return new int[]{((Number) r[0]).intValue(), r[1] == null ? 0 : ((Number) r[1]).intValue()};
    }

    /** Samples a line one editor has just checked: 25% when high risk, else 10%. True when sampled. Inside the caller's transaction. */
    public boolean maybeSample(Obligation o, ObligationReview row, boolean highRisk) {
        int percent = highRisk ? AuditSampler.HIGH_RISK_PERCENT : AuditSampler.ACCEPTED_PERCENT;
        if (!dice.sampled(o.code + "|" + row.id, percent)) return false;
        save(o, row, highRisk ? AuditSampler.KIND_HIGH_RISK : AuditSampler.KIND_ACCEPTED, null);
        return true;
    }

    /** Samples one in five lines of a batch. Returns how many. Inside the caller's transaction. */
    public int sampleBatch(Map<Obligation, ObligationReview> lines, String batchId) {
        Map<String, Obligation> byCode = new LinkedHashMap<>();
        lines.keySet().forEach(o -> byCode.put(o.code, o));
        List<String> picked = AuditSampler.batchPicks(new ArrayList<>(byCode.keySet()), batchId);
        for (String code : picked) {
            Obligation o = byCode.get(code);
            save(o, lines.get(o), AuditSampler.KIND_BATCH, batchId);
        }
        return picked.size();
    }

    private void save(Obligation o, ObligationReview row, String kind, String batchId) {
        ObligationAudit a = new ObligationAudit();
        a.obligationCode = o.code; a.reviewId = row.id; a.sampleKind = kind; a.dutyType = o.dutyType == null ? null : o.dutyType.dbValue();
        a.batchId = batchId; a.acceptedBy = row.actor; a.sampledAt = clock.instant();
        audits.save(a);
    }

    /** Open audits of a line are cancelled when its verdict is taken back or changed. Inside the caller's transaction. */
    public void cancelOpen(String code) {
        for (ObligationAudit a : audits.findByObligationCodeAndStatus(code, ObligationAudit.OPEN)) a.status = ObligationAudit.CANCELLED;
    }

    /** One line in the audit queue; {@code duty} doesn't say who checked it. */
    public record AuditItem(long id, String sampleKind, Instant sampledAt, ReviewQueue.ReviewItem duty) {}

    /** {@code hiddenYours}: open audits of lines this editor checked, which they can't audit. */
    public record AuditPage(List<AuditItem> items, int page, int size, long total, long hiddenYours, long editors, String note) {}

    @Transactional(readOnly = true)
    public AuditPage queue(String editor, int page, int size) {
        int n = Math.max(1, Math.min(size, MAX_PAGE));
        Page<ObligationAudit> p = audits.findByStatusAndAcceptedByNotOrderBySampledAtAscIdAsc(ObligationAudit.OPEN, editor,
                PageRequest.of(Math.max(0, page), n));
        Map<String, ReviewQueue.ReviewItem> duties = new HashMap<>();
        for (ReviewQueue.ReviewItem i : queue.itemsFor(p.getContent().stream().map(a -> a.obligationCode).distinct().toList()))
            duties.put(i.row().code(), i);
        List<AuditItem> items = new ArrayList<>();
        for (ObligationAudit a : p.getContent()) {
            ReviewQueue.ReviewItem duty = duties.get(a.obligationCode);
            if (duty != null) items.add(new AuditItem(a.id, a.sampleKind, a.sampledAt, duty.blind()));
        }
        long editors = editors();
        return new AuditPage(items, p.getNumber(), n, p.getTotalElements(), audits.countByStatusAndAcceptedBy(ObligationAudit.OPEN, editor),
                editors, editors < 2 ? ONE_EDITOR_AUDIT : null);
    }

    static final String ONE_EDITOR_AUDIT = "Only one editor account exists, so nobody else can audit the lines it checked.";

    /** {@code reopened}: lines sent back to the queue; {@code batchReopened}: the fail reopened the line's whole batch. */
    public record AuditResult(long id, String code, String verdict, List<String> reopened, boolean batchReopened, String message) {}

    /**
     * Records an audit. A fail needs a reason and sends the line back to the queue (its whole batch for a batch line).
     *
     * @throws ConflictException when already audited, the line is the editor's own, or it changed since it was sampled
     */
    @Transactional(noRollbackFor = ConflictException.class)
    public AuditResult decide(long id, String verdict, String reasonCode, String note, String actor) {
        boolean pass;
        if ("pass".equals(verdict)) pass = true;
        else if ("fail".equals(verdict)) pass = false;
        else throw new IllegalArgumentException("verdict is pass or fail.");
        String reason = ReviewVerdicts.reason(reasonCode, note, !pass);
        String n = ReviewVerdicts.note(note);
        ObligationAudit a = audits.lockById(id).orElseThrow(() -> new NotFoundException("Audit " + id));
        if (!ObligationAudit.OPEN.equals(a.status)) throw new ConflictException("This line was already audited, or its audit was cancelled.");
        if (actor.equals(a.acceptedBy)) throw new ConflictException("You checked this line, so another editor has to audit it.");
        Obligation o = obligations.lockByCode(a.obligationCode).orElseThrow(() -> new NotFoundException("Obligation " + a.obligationCode));
        Optional<ObligationReview> last = reviews.findFirstByObligationCodeOrderByAtDescIdDesc(o.code);
        if (o.retired() || last.isEmpty() || !Objects.equals(last.get().id, a.reviewId)) {
            a.status = ObligationAudit.CANCELLED;
            throw new ConflictException("This line changed since it was sampled, so its audit is cancelled.");
        }
        a.status = pass ? ObligationAudit.PASSED : ObligationAudit.FAILED;
        a.reasonCode = reason; a.note = n; a.auditedBy = actor; a.auditedAt = clock.instant();
        auditLog.save(AuditLog.of(actor, "audit_" + verdict, "obligation", o.code,
                json.createObjectNode().put("audit", id).put("reason", reason)));
        if (pass) return new AuditResult(id, o.code, verdict, List.of(), false, "Audit passed.");

        List<String> reopened = new ArrayList<>();
        reopen(o, "audit_failed", reason, "Audit found an error" + (n == null ? "." : ": " + n), actor);
        reopened.add(o.code);
        boolean batch = a.batchId != null;
        if (batch) {
            for (ObligationReview r : reviews.findByBatchIdOrderByIdAsc(a.batchId)) {
                if (r.obligationCode.equals(o.code)) continue;
                Obligation other = obligations.findByCode(r.obligationCode).orElse(null);
                if (other == null || other.retired()) continue;
                Optional<ObligationReview> otherLast = reviews.findFirstByObligationCodeOrderByAtDescIdDesc(other.code);
                if (otherLast.isEmpty() || !Objects.equals(otherLast.get().id, r.id)) continue; // decided again since
                reopen(other, "batch_reopened", reason, "Batch reopened: an audit found an error in " + o.code + ".", actor);
                reopened.add(other.code);
            }
        }
        return new AuditResult(id, o.code, verdict, reopened, batch,
                batch ? reopened.size() + " lines of the batch are back in the queue." : "The line is back in the queue.");
    }

    /** Back to "to check", with a take-back row in its history. Inside the caller's transaction. */
    private void reopen(Obligation o, String why, String reason, String note, String actor) {
        o.markReviewed(false, null, null);
        o.reopenedReason = why;
        cancelOpen(o.code);
        recorder.record(o, ParagraphIndex.of(o.document), Verdict.TAKE_BACK, reason, note, actor, Map.of(), List.of(), null);
    }
}
