package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Which duties are high risk for review: one with a date (fixed, recurring or takes effect), a return to RBI, a
 * prohibition, a board approval, or a theme RBI has penalised. High-risk duties come first in the review queue, need a
 * second editor while their duty type is in full second checks, are audited more often and can't be batch accepted.
 * Pure.
 */
public final class DutyRisk {
    private DutyRisk() {}

    static final Set<DueKind> DATED = Set.of(DueKind.FIXED, DueKind.RECURRING, DueKind.TAKES_EFFECT);
    static final Set<DutyType> RISKY_TYPES = Set.of(DutyType.RETURN, DutyType.PROHIBITION, DutyType.BOARD_APPROVAL);

    /** One reason a line is high risk or needs a look first, as a chip on the review screen. */
    public record Reason(String code, String label) {}

    public static final Reason OPEN_REPORT = new Reason("open_report", "Reader report");
    public static final Reason DATED_DUE = new Reason("dated_due", "Has a date");
    public static final Reason RETURN = new Reason("return", "Return to RBI");
    public static final Reason PROHIBITION = new Reason("prohibition", "Prohibition");
    public static final Reason BOARD_APPROVAL = new Reason("board_approval", "Board approval");
    public static final Reason PENALISED = new Reason("penalised_theme", "RBI has penalised this theme");
    public static final Reason FAILED_CHECK = new Reason("failed_check", "An automatic check failed");
    public static final Reason CHECKER_PARTLY = new Reason("ai_checker_partly", "AI checker: partly supported");
    public static final Reason CHECKER_NOT = new Reason("ai_checker_does_not_support", "AI checker: not supported");
    public static final Reason SECOND_CHECK_FAILED = new Reason("second_check_failed", "Second check failed");
    public static final Reason AUDIT_FAILED = new Reason("audit_failed", "Audit found an error");
    public static final Reason BATCH_REOPENED = new Reason("batch_reopened", "Batch reopened");

    /** The queue's groups, in the order they are worked. */
    public enum Group {
        REPORTS("reports"), HIGH_RISK("high_risk"), FAILED_CHECKS("failed_checks"), REST("rest");
        public final String value;
        Group(String value) { this.value = value; }
    }

    public static boolean highRisk(DueKind due, DutyType type, boolean penalisedTheme) {
        return penalisedTheme || due != null && DATED.contains(due) || type != null && RISKY_TYPES.contains(type);
    }

    public static boolean highRisk(Obligation o) {
        return highRisk(o.dueKind, o.dutyType, o.penalisedTheme);
    }

    /** True when an automatic check failed, the AI checker doubts it, or a second check or audit sent it back. */
    public static boolean failedChecks(Obligation o) {
        return Boolean.FALSE.equals(o.checkSentenceFound) || Boolean.FALSE.equals(o.checkFactsMatch)
                || Boolean.FALSE.equals(o.checkMeaningKept) || Boolean.FALSE.equals(o.checkDueRead)
                || o.aiCheckerDoubts() || o.reopenedReason != null;
    }

    /** Every reason that applies, reader reports first. */
    public static List<Reason> reasons(Obligation o, boolean openReport) {
        List<Reason> out = new ArrayList<>();
        if (openReport) out.add(OPEN_REPORT);
        if (o.dueKind != null && DATED.contains(o.dueKind)) out.add(DATED_DUE);
        if (o.dutyType == DutyType.RETURN) out.add(RETURN);
        if (o.dutyType == DutyType.PROHIBITION) out.add(PROHIBITION);
        if (o.dutyType == DutyType.BOARD_APPROVAL) out.add(BOARD_APPROVAL);
        if (o.penalisedTheme) out.add(PENALISED);
        if (Boolean.FALSE.equals(o.checkSentenceFound) || Boolean.FALSE.equals(o.checkFactsMatch)
                || Boolean.FALSE.equals(o.checkMeaningKept) || Boolean.FALSE.equals(o.checkDueRead)) out.add(FAILED_CHECK);
        if (Obligation.AI_CHECK_PARTLY.equals(o.aiCheck)) out.add(CHECKER_PARTLY);
        if (Obligation.AI_CHECK_DOES_NOT_SUPPORT.equals(o.aiCheck)) out.add(CHECKER_NOT);
        if ("second_check_failed".equals(o.reopenedReason)) out.add(SECOND_CHECK_FAILED);
        if ("audit_failed".equals(o.reopenedReason)) out.add(AUDIT_FAILED);
        if ("batch_reopened".equals(o.reopenedReason)) out.add(BATCH_REOPENED);
        return out;
    }

    /** The first group that fits: reader reports, then high risk, then failed checks, then the rest. */
    public static Group group(Obligation o, boolean openReport) {
        if (openReport) return Group.REPORTS;
        if (highRisk(o)) return Group.HIGH_RISK;
        if (failedChecks(o)) return Group.FAILED_CHECKS;
        return Group.REST;
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(84)
    public static final class Description extends PartDescription {
        public Description() {
            super("review-order", "Which duties an editor checks first",
                    "Admin, Review duties: the order of the queue, second checks, audits and batch accept.",
                    List.of(
                            "A duty is high risk when it has a date (fixed, recurring or takes effect), is a return to RBI, a prohibition or a board approval, or is on a theme RBI has penalised.",
                            "The queue shows duties with an open reader report first, then high-risk duties, then duties where an automatic check failed, the AI checker doubted it, or a second check or audit sent it back, then the rest.",
                            "Within each group the newest document comes first, then the document's own order.",
                            "Working one document at a time shows its duties in the document's order with how many are left."),
                    List.of(
                            "Whether a duty is high risk follows its due kind and duty type, which our rules or the AI may have set wrongly until an editor sorts it.",
                            "Many duties have a date, so the high-risk group is large."));
        }
    }
}
