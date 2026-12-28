package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.review.ReviewCoverage.CoverageRow;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** What readers see of the review work: how much each entity type's register is checked, and "Report an error". */
@RestController
@RequestMapping("/api")
public class ReviewPublicController {
    private final ReviewCoverage coverage;
    private final ErrorReports reports;

    public ReviewPublicController(ReviewCoverage coverage, ErrorReports reports) {
        this.coverage = coverage; this.reports = reports;
    }

    /** Per entity type: live duties, how many an editor checked, and the editor's target. */
    @GetMapping("/review-coverage")
    public List<CoverageRow> coverage() {
        return coverage.all();
    }

    /** {@code type}: one of {@link ReportKinds#TYPES}, "other" when left out. */
    public record ReportRequest(String obligationCode, String message, String contact, String type) {}

    /** The reader's private tracking link: /reports/{token}. */
    public record ReportReceipt(String token) {}

    /** A reader's report on a duty. 202: an editor reads it; the token opens its tracking page. */
    @PostMapping("/reports")
    public ResponseEntity<ReportReceipt> report(@RequestBody ReportRequest body) {
        return ResponseEntity.accepted().body(new ReportReceipt(reports.submit(body.obligationCode(), body.message(), body.contact(), body.type())));
    }

    /** Where a reader's report stands: type, status, the editor's note and dates; never the message or contact. */
    @GetMapping("/reports/{token}")
    public ErrorReports.PublicReport track(@PathVariable String token) {
        return reports.track(token);
    }
}
