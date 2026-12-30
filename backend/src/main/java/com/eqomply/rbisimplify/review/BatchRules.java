package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.eqomply.rbisimplify.obligation.DutyRisk;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.ReviewState;
import com.eqomply.rbisimplify.obligation.SourceTag;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Which lines an editor may accept together, at most 10 from one document: only lines that passed every automatic
 * check, are not high risk, are still to check and wait for no second check. Batch accept is off while more than 3% of
 * batch lines audited in the last 30 days had errors. Pure.
 */
public final class BatchRules {
    private BatchRules() {}

    public static final int MAX = 10;
    public static final double MAX_ERROR_RATE = 3.0;

    /** Why a line can't be batch accepted, or null when it can. */
    public static String refusal(Obligation o) {
        if (o.retired()) return "retired";
        if (o.secondCheckPending()) return "waits for a second check";
        if (o.reviewState != ReviewState.UNCHECKED) return "already checked";
        if (DutyRisk.highRisk(o)) return "high risk";
        if (SourceTag.of(o).kind() != SourceTag.Kind.AUTO_CHECKED) return "not passed every automatic check";
        return null;
    }

    /** Null while batch accept is on, else why it is off. */
    public static String offBecause(int audited30, int errors30) {
        Double rate = SecondCheckPolicy.rate(errors30, audited30);
        if (rate == null || rate <= MAX_ERROR_RATE) return null;
        return "Batch accept is off: " + errors30 + " of " + audited30 + " batch lines audited in the last 30 days had errors ("
                + SecondCheckPolicy.percent(rate) + ", over 3%).";
    }

    /** What the admin's How it works page says about batch accept. Keep it true when the rules above change. */
    @Component
    @Order(87)
    public static final class Description extends PartDescription {
        public Description() {
            super("batch-accept", "Accepting clean lines together",
                    "Admin, Document completeness: Accept up to 10 clean lines.",
                    List.of(
                            "An editor can accept up to 10 lines of one document at once, all or none.",
                            "Only lines that passed every automatic check, are not high risk, are still to check and wait for no second check can be accepted this way.",
                            "Each line gets its own verdict in its history, with the batch it was part of.",
                            "One in five lines of each batch goes to the blind audit; an audit error sends the whole batch back to the queue.",
                            "Batch accept is off while more than 3% of batch lines audited in the last 30 days had errors."),
                    List.of(
                            "Lines that passed the automatic checks can still be wrong in ways the checks don't read, such as who the duty covers."));
        }
    }
}
