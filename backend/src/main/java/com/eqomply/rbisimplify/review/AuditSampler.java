package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.eqomply.rbisimplify.obligation.QuoteSpan;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

/**
 * Which checked lines go to the blind audit. A line checked by one editor is sampled at 10%, a high-risk one at 25%,
 * and one in five lines of each batch accept. The pick is a fingerprint of the duty and its verdict, so it is the same
 * every time it is worked out, but the editor can't tell beforehand. Pure.
 */
public final class AuditSampler {
    private AuditSampler() {}

    public static final int ACCEPTED_PERCENT = 10;
    public static final int HIGH_RISK_PERCENT = 25;
    public static final int BATCH_PERCENT = 20;

    public static final String KIND_ACCEPTED = "accepted", KIND_HIGH_RISK = "high_risk", KIND_BATCH = "batch";

    /** A number from 0 to 99 that only the key decides. */
    static int roll(String key) {
        String sha = QuoteSpan.sha(key);
        return (int) (Long.parseLong(sha.substring(0, 8), 16) % 100);
    }

    /** True when the line checked by this verdict is sampled at {@code percent}. */
    public static boolean sampled(String key, int percent) {
        return roll(key) < percent;
    }

    /** One in five of a batch, at least one: the lines whose fingerprint with the batch comes first. */
    public static List<String> batchPicks(List<String> codes, String batchId) {
        int n = (int) Math.ceil(codes.size() * BATCH_PERCENT / 100.0);
        return codes.stream().sorted(Comparator.comparing((String c) -> QuoteSpan.sha(batchId + "|" + c))).limit(n).toList();
    }

    /** What the admin's How it works page says about the audit. Keep it true when the rules above change. */
    @Component
    @Order(86)
    public static final class Description extends PartDescription {
        public Description() {
            super("audit-sampling", "Blind audit of checked lines",
                    "Admin, Audit queue: lines other editors checked.",
                    List.of(
                            "When a line is checked by one editor, 10% are sampled for an audit, 25% of high-risk lines, and one in five lines of every batch accept.",
                            "The audit queue doesn't say who checked a line, and never shows an editor the lines they checked themselves.",
                            "An audit passes or fails; a fail needs a reason and sends the line back to the queue. A fail on a batch line sends the whole batch back.",
                            "Each duty type's audit error rate, over all time and the last 30 days, decides whether its high-risk lines need a second editor."),
                    List.of(
                            "With only one editor account, the audit queue stays empty: nobody else can audit.",
                            "Lines checked twice (by a second check) are not sampled again."));
        }
    }
}
