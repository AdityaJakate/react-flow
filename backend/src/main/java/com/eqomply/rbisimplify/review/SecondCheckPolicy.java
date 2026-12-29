package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * When an editor's verdict waits for a second editor. Always: an edit that changes a meaning word, a number, a date or
 * the citation, and a reject of a high-risk duty. While a duty type is in full second checks: every accept, edit or add
 * of a high-risk duty of that type. A type moves to sampling once 100 of its lines were audited with at most 2% errors
 * and its last 30 days' audit error rate is at most 2%; a higher rate puts it back. Pure.
 */
public final class SecondCheckPolicy {
    private SecondCheckPolicy() {}

    public static final int SAMPLE_AFTER_AUDITED = 100;
    public static final double MAX_ERROR_RATE = 2.0;

    public enum Mode {
        FULL("full"), SAMPLE("sample");
        public final String value;
        Mode(String value) { this.value = value; }
    }

    /** One duty type's audits: all of them, and those of the last 30 days. */
    public record Audits(int audited, int errors, int audited30, int errors30) {
        public static final Audits NONE = new Audits(0, 0, 0, 0);

        public Double errorRate() { return rate(errors, audited); }

        public Double errorRate30() { return rate(errors30, audited30); }
    }

    /** The mode and why, in one plain sentence. */
    public record Decision(Mode mode, String why) {}

    public static Decision mode(Audits a) {
        if (a.audited() < SAMPLE_AFTER_AUDITED)
            return new Decision(Mode.FULL, "Full second checks until " + SAMPLE_AFTER_AUDITED + " lines are audited (" + a.audited() + " so far).");
        if (a.errorRate() > MAX_ERROR_RATE)
            return new Decision(Mode.FULL, "Full second checks: " + percent(a.errorRate()) + " of audited lines had errors, over 2%.");
        Double recent = a.errorRate30();
        if (recent != null && recent > MAX_ERROR_RATE)
            return new Decision(Mode.FULL, "Back to full second checks: " + percent(recent) + " of lines audited in the last 30 days had errors, over 2%.");
        return new Decision(Mode.SAMPLE, "Sampled: " + a.audited() + " lines audited at " + percent(a.errorRate())
                + " errors, so high-risk lines are checked by a 25% audit instead of a second editor.");
    }

    /** The kind of second check a verdict waits for, or null when it doesn't wait. */
    public static String waitFor(Verdict v, boolean highRisk, Mode mode, boolean meaningChanged) {
        return switch (v) {
            case EDIT -> meaningChanged ? "edit" : highRisk && mode == Mode.FULL ? "high_risk_edit" : null;
            case REJECT -> highRisk ? "reject" : null;
            case ACCEPT -> highRisk && mode == Mode.FULL ? "high_risk_accept" : null;
            case ADD -> highRisk && mode == Mode.FULL ? "high_risk_add" : null;
            default -> null;
        };
    }

    /** What waits, in the words of a verdict's message. */
    public static String waitWords(String reason, List<DutyEdit.MeaningChange> changes) {
        if ("edit".equals(reason)) return changes.isEmpty() ? "the edit changes its meaning" : changes.get(0).words;
        if ("reject".equals(reason)) return "it is a high-risk duty, so it is retired only once a second editor agrees";
        return "high-risk lines of this duty type need a second editor until audits show they are reliable";
    }

    static Double rate(int part, int whole) {
        return whole == 0 ? null : Math.round(1000.0 * part / whole) / 10.0;
    }

    static String percent(Double rate) {
        return rate == null ? "no" : (rate == Math.rint(rate) ? String.valueOf(rate.intValue()) : String.valueOf(rate)) + "%";
    }

    /** What the admin's How it works page says about second checks. Keep it true when the rules above change. */
    @Component
    @Order(85)
    public static final class Description extends PartDescription {
        public Description() {
            super("second-checks", "Second checks by another editor",
                    "Admin, Review duties: every verdict an editor records.",
                    List.of(
                            "An edit that changes a meaning word (must, may, not, at least, provided that), a number, a date or the citation waits for a second editor.",
                            "Rejecting a high-risk duty waits for a second editor; the duty stays in the register until the second check passes.",
                            "Merging a high-risk duty into another waits for a second editor too; if that second check fails, the merged duties come back to check.",
                            "While a duty type is in full second checks, every accept, edit or added duty that is high risk waits for a second editor too.",
                            "A duty type moves to sampling once 100 of its lines were audited with at most 2% errors; then a 25% audit takes the place of the second editor.",
                            "If more than 2% of a type's lines audited in the last 30 days had errors, the type goes back to full second checks.",
                            "The second check must be made by a different editor. A line waiting for one shows \"Edited, second check pending\" or \"Checked once, second check pending\" and is left out of the calendar.",
                            "A failed second check sends the line back to the queue; every verdict is kept in the duty's history."),
                    List.of(
                            "With only one editor account, lines that wait for a second check stay pending.",
                            "A change is compared word by word and figure by figure, so rewording a number (\"fourteen\" for \"14\") is not a change, but any new meaning word is."));
        }
    }
}
