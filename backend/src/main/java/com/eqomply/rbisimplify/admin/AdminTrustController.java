package com.eqomply.rbisimplify.admin;

import com.eqomply.rbisimplify.common.DbValued;
import com.eqomply.rbisimplify.obligation.ObligationClassificationService;
import com.eqomply.rbisimplify.obligation.ObligationRepository;
import com.eqomply.rbisimplify.review.ReviewVerdicts;
import com.eqomply.rbisimplify.obligation.ObligationReviewService;
import com.eqomply.rbisimplify.obligation.ObligationReviewService.ReviewPage;
import com.eqomply.rbisimplify.obligation.ObligationReviewService.ReviewRow;
import com.eqomply.rbisimplify.obligation.ReviewState;
import com.eqomply.rbisimplify.obligation.TrustGate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Editors' tools for trusting the register: reviewing and sorting obligations, and the trust numbers. */
@RestController
@RequestMapping("/api/admin")
public class AdminTrustController {
    private final ObligationReviewService reviews;
    private final ObligationClassificationService classifications;
    private final TrustGate gate;
    private final ReviewVerdicts verdicts;
    private final ObligationRepository obligations;

    public AdminTrustController(ObligationReviewService reviews, ObligationClassificationService classifications, TrustGate gate,
                                ReviewVerdicts verdicts, ObligationRepository obligations) {
        this.reviews = reviews; this.classifications = classifications; this.gate = gate; this.verdicts = verdicts;
        this.obligations = obligations;
    }

    /** {@code reviewed} is required: a body without it must not quietly take a review mark back. */
    public record ReviewRequest(Boolean reviewed) {}

    /**
     * Marks an obligation as checked against RBI's text (reviewed: true, the verdict accept), or takes the mark back
     * (false, the verdict take_back). Both are kept in the duty's review record.
     */
    @PostMapping("/obligations/{code}/review")
    public ReviewRow review(@PathVariable String code, @RequestBody ReviewRequest body, Authentication a) {
        if (body.reviewed() == null) throw new IllegalArgumentException("Say whether the obligation is reviewed: true or false.");
        verdicts.decide(code, new ReviewVerdicts.Request(body.reviewed() ? "accept" : "take_back", null, null, null, null, null, null), a.getName());
        return ReviewRow.of(obligations.findByCode(code).orElseThrow());
    }

    /** An editor's duty type ("return") and functions (["cco"]; absent means none). */
    public record ClassificationRequest(String dutyType, List<String> functions) {}

    /** Sets an obligation's duty type and functions as an editor's choice, which later AI re-runs keep. */
    @PutMapping("/obligations/{code}/classification")
    public ReviewRow classify(@PathVariable String code, @RequestBody ClassificationRequest body, Authentication a) {
        return classifications.classify(code, body.dutyType(), body.functions(), a.getName());
    }

    /** The review queue: obligations in one review state ("unchecked" or "reviewed"), newest documents first. */
    @GetMapping("/obligations")
    public ReviewPage queue(@RequestParam(defaultValue = "unchecked") String state,
                            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return reviews.queue(DbValued.fromDb(ReviewState.class, state), page, size);
    }

    /** The trust numbers: obligations of ended documents in the register, unverified quotes shown, and undated share. */
    @GetMapping("/trust")
    public TrustGate.Metrics trust() {
        return gate.metrics();
    }
}
