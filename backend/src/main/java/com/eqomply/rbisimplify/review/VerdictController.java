package com.eqomply.rbisimplify.review;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Editors' verdicts on duties and what keeps them honest: the review record, second checks by another editor, the
 * blind audit, review stats per duty type and batch accept.
 */
@RestController
@RequestMapping("/api/admin")
public class VerdictController {
    private final ReviewVerdicts verdicts;
    private final ReviewAudits audits;
    private final ReviewStats stats;
    private final BatchAccepts batches;
    private final ReviewQueue queue;

    public VerdictController(ReviewVerdicts verdicts, ReviewAudits audits, ReviewStats stats, BatchAccepts batches, ReviewQueue queue) {
        this.verdicts = verdicts; this.audits = audits; this.stats = stats; this.batches = batches; this.queue = queue;
    }

    @GetMapping("/review/reasons")
    public List<ReasonCode.View> reasons() {
        return ReasonCode.views();
    }

    @PostMapping("/obligations/{code}/verdict")
    public ReviewVerdicts.Result verdict(@PathVariable String code, @RequestBody ReviewVerdicts.Request body, Authentication a) {
        return verdicts.decide(code, body, a.getName());
    }

    /** A duty the AI missed, added by an editor. 201. */
    @PostMapping("/documents/{code}/duties")
    public ResponseEntity<ReviewVerdicts.Result> add(@PathVariable String code, @RequestBody ReviewVerdicts.NewDuty body, Authentication a) {
        return ResponseEntity.status(HttpStatus.CREATED).body(verdicts.add(code, body, a.getName()));
    }

    @GetMapping("/obligations/{code}/history")
    public ReviewVerdicts.History history(@PathVariable String code) {
        return verdicts.history(code, queue.aiChecks(code));
    }

    @GetMapping("/second-checks")
    public ReviewStats.SecondCheckPage secondChecks(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
                                                    Authentication a) {
        return stats.secondChecks(a.getName(), page, size);
    }

    @GetMapping("/audit-queue")
    public ReviewAudits.AuditPage auditQueue(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
                                             Authentication a) {
        return audits.queue(a.getName(), page, size);
    }

    /** {@code verdict}: pass or fail; a fail needs {@code reasonCode}. */
    public record AuditRequest(String verdict, String reasonCode, String note) {}

    @PostMapping("/audit/{id}")
    public ReviewAudits.AuditResult audit(@PathVariable long id, @RequestBody AuditRequest body, Authentication a) {
        return audits.decide(id, body.verdict(), body.reasonCode(), body.note(), a.getName());
    }

    @GetMapping("/review-stats")
    public ReviewStats.Stats reviewStats() {
        return stats.stats();
    }

    @GetMapping("/documents/{code}/batch-accept")
    public BatchAccepts.Eligibility batchEligibility(@PathVariable String code) {
        return batches.eligibility(code);
    }

    public record BatchRequest(List<String> codes) {}

    @PostMapping("/documents/{code}/batch-accept")
    public BatchAccepts.Done batchAccept(@PathVariable String code, @RequestBody BatchRequest body, Authentication a) {
        return batches.accept(code, body.codes(), a.getName());
    }
}
