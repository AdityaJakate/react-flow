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

    public record ReportRequest(String obligationCode, String message, String contact) {}

    /** A reader's report on a duty. 202: an editor reads it. */
    @PostMapping("/reports")
    public ResponseEntity<Void> report(@RequestBody ReportRequest body) {
        reports.submit(body.obligationCode(), body.message(), body.contact());
        return ResponseEntity.accepted().build();
    }
}
