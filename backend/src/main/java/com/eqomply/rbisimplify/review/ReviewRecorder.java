package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.ObligationText.FieldChange;
import com.eqomply.rbisimplify.obligation.ParagraphIndex;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Adds one row to a duty's review record, with the fingerprints of RBI's text and of the duty's line as they stand.
 * The only writer of obligation_review. Callers run inside their own transaction.
 */
@Component
public class ReviewRecorder {
    private final ObligationReviewRepository reviews;
    private final ObjectMapper json;
    private final Clock clock;

    public ReviewRecorder(ObligationReviewRepository reviews, ObjectMapper json, Clock clock) {
        this.reviews = reviews; this.json = json; this.clock = clock;
    }

    /**
     * @param index   RBI's text of the duty's document (its fingerprint is taken from the paragraphs the review screen shows)
     * @param changes field to before and after; empty for none
     * @param related the duties a split made or a merge retired
     */
    public ObligationReview record(Obligation o, ParagraphIndex index, Verdict v, String reasonCode, String note, String actor,
                                   Map<String, FieldChange> changes, List<String> related, String batchId) {
        ObligationReview r = new ObligationReview();
        r.obligationCode = o.code;
        r.verdict = v.value;
        r.reasonCode = reasonCode;
        r.note = note;
        r.actor = actor;
        r.at = clock.instant();
        List<String> shown = ReviewQueue.paragraphs(index, o.para, o.quotePara).stream().map(ReviewQueue.ParagraphText::text).toList();
        r.textSha = ReviewFingerprints.textSha(shown, o.quote);
        r.aiLineSha = ReviewFingerprints.aiLineSha(o);
        ObjectNode c = json.createObjectNode();
        if (changes != null) changes.forEach((field, fc) -> c.putObject(field).put("before", fc.old()).put("after", fc.now()));
        r.changes = c;
        r.relatedCodes = related == null ? new ArrayList<>() : new ArrayList<>(related);
        r.batchId = batchId;
        return reviews.save(r);
    }
}
