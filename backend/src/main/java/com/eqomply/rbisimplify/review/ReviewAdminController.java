package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.review.ErrorReports.ReportPage;
import com.eqomply.rbisimplify.review.ErrorReports.ReportView;
import com.eqomply.rbisimplify.review.ReviewCoverage.CoverageRow;
import com.eqomply.rbisimplify.review.ReviewQueue.ReviewItem;
import com.eqomply.rbisimplify.review.ReviewQueue.ReviewQueuePage;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** The editor review screen: the queue with RBI's text, who each duty covers, review targets and readers' reports. */
@RestController
@RequestMapping("/api/admin")
public class ReviewAdminController {
    private final ReviewQueue queue;
    private final ApplicabilityEdits applicability;
    private final ReviewCoverage coverage;
    private final ErrorReports reports;

    public ReviewAdminController(ReviewQueue queue, ApplicabilityEdits applicability, ReviewCoverage coverage, ErrorReports reports) {
        this.queue = queue; this.applicability = applicability; this.coverage = coverage; this.reports = reports;
    }

    /**
     * withReports: only duties readers sent a report about, in either state; total counts those. order: risk (default)
     * or register. mode=document: one document's duties in its own order, with progress (needs document).
     */
    @GetMapping("/review/queue")
    public ReviewQueuePage queue(@RequestParam(defaultValue = "unchecked") String state,
                                 @RequestParam(required = false) String entityType, @RequestParam(required = false) String document,
                                 @RequestParam(defaultValue = "false") boolean withReports,
                                 @RequestParam(defaultValue = "risk") String order, @RequestParam(required = false) String mode,
                                 @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        ReviewQueue.Order o;
        if ("document".equals(mode)) o = ReviewQueue.Order.DOCUMENT;
        else if (mode != null && !mode.isBlank()) throw new IllegalArgumentException("mode is document, or left out.");
        else if ("risk".equals(order)) o = ReviewQueue.Order.RISK;
        else if ("register".equals(order)) o = ReviewQueue.Order.REGISTER;
        else throw new IllegalArgumentException("order is risk or register.");
        return queue.page(state, new ReviewQueue.Filter(blankToNull(entityType), blankToNull(document), withReports), o, page, size);
    }

    /** One duty as the review screen shows it, in any review state. */
    @GetMapping("/review/items/{code}")
    public ReviewItem item(@PathVariable String code) {
        return queue.item(code);
    }

    /** {@code rule} null covers everyone the document covers. */
    public record ApplicabilityRequest(JsonNode rule) {}

    @PutMapping("/obligations/{code}/applicability")
    public ReviewItem setApplicability(@PathVariable String code, @RequestBody ApplicabilityRequest body, Authentication a) {
        applicability.set(code, body.rule(), a.getName());
        return queue.item(code);
    }

    public record TargetRequest(Integer targetPercent, LocalDate targetBy, String note) {}

    @PutMapping("/review-targets/{type}")
    public CoverageRow setTarget(@PathVariable String type, @RequestBody TargetRequest body, Authentication a) {
        return coverage.setTarget(type, body.targetPercent(), body.targetBy(), body.note(), a.getName());
    }

    @DeleteMapping("/review-targets/{type}")
    public ResponseEntity<Void> clearTarget(@PathVariable String type, Authentication a) {
        coverage.clearTarget(type, a.getName());
        return ResponseEntity.noContent().build();
    }

    /** status: new (open), done (closed), all, or one status; type: one report type, or left out for all. */
    @GetMapping("/reports")
    public ReportPage reports(@RequestParam(defaultValue = "new") String status, @RequestParam(required = false) String type,
                              @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return reports.list(status, blankToNull(type), page, size);
    }

    @GetMapping("/obligations/{code}/reports")
    public List<ReportView> reportsFor(@PathVariable String code) {
        return reports.forObligation(code);
    }

    /** {@code note}: shown to the reader on the tracking page; left out keeps the note as it is. */
    public record ReportStatusRequest(String status, String note) {}

    @PutMapping("/reports/{id}")
    public ReportView setReportStatus(@PathVariable long id, @RequestBody ReportStatusRequest body, Authentication a) {
        return reports.setStatus(id, body.status(), body.note(), a.getName());
    }

    /** The reader's contact, to reply; every reveal is written to the admin log. */
    @PostMapping("/reports/{id}/contact/reveal")
    public ErrorReports.Revealed revealContact(@PathVariable long id, Authentication a) {
        return reports.revealContact(id, a.getName());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
