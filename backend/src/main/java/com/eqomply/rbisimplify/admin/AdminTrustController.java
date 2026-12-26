package com.eqomply.rbisimplify.admin;

import com.eqomply.rbisimplify.common.DbValued;
import com.eqomply.rbisimplify.obligation.ObligationReviewService;
import com.eqomply.rbisimplify.obligation.ObligationReviewService.ReviewPage;
import com.eqomply.rbisimplify.obligation.ObligationReviewService.ReviewRow;
import com.eqomply.rbisimplify.obligation.ReviewState;
import com.eqomply.rbisimplify.obligation.TrustGate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Editors' tools for trusting the register: reviewing obligations and the trust numbers. */
@RestController
@RequestMapping("/api/admin")
public class AdminTrustController {
    private final ObligationReviewService reviews;
    private final TrustGate gate;

    public AdminTrustController(ObligationReviewService reviews, TrustGate gate) {
        this.reviews = reviews; this.gate = gate;
    }

    /** {@code reviewed} is required: a body without it must not quietly take a review mark back. */
    public record ReviewRequest(Boolean reviewed) {}

    /** Marks an obligation as checked against RBI's text (reviewed: true), or takes the mark back. */
    @PostMapping("/obligations/{code}/review")
    public ReviewRow review(@PathVariable String code, @RequestBody ReviewRequest body, Authentication a) {
        if (body.reviewed() == null) throw new IllegalArgumentException("Say whether the obligation is reviewed: true or false.");
        return reviews.review(code, body.reviewed(), a.getName());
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
