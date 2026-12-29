package com.eqomply.rbisimplify.export;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.eqomply.rbisimplify.obligation.DutyType;
import com.eqomply.rbisimplify.obligation.SourceTag;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * Which lines leave the app in a file or an email. AI drafts no check has passed are left out of exports, the calendar
 * and the weekly email. The calendar also leaves out lines that passed only the automatic checks when the duty is a
 * high-risk one (a return, a prohibition, a board approval, or a theme RBI has penalised): those reach a calendar
 * only once an editor has checked them. Pure.
 */
public final class ExportGate {
    private ExportGate() {}

    static final Set<String> HIGH_RISK_TYPES = Set.of(DutyType.RETURN.dbValue(), DutyType.PROHIBITION.dbValue(),
            DutyType.BOARD_APPROVAL.dbValue());

    /** Why the lines left out are left out, for the files' header lines. */
    public static final String AI_DRAFT_REASON = "AI drafts that no automatic check has passed";
    public static final String HIGH_RISK_REASON = "dated returns, prohibitions, board approvals and penalised themes not yet checked by an editor";

    public static boolean aiDraft(String tagKind) {
        return SourceTag.Kind.AI_UNCHECKED.name().equals(tagKind);
    }

    public static boolean secondCheckPending(String tagKind) {
        return SourceTag.Kind.SECOND_CHECK_PENDING.name().equals(tagKind);
    }

    public static boolean highRisk(String dutyType, boolean penalisedTheme) {
        return penalisedTheme || dutyType != null && HIGH_RISK_TYPES.contains(dutyType);
    }

    /** True when a line with this tag reaches the CSV: never an AI draft. */
    public static boolean inRegisterFile(String tagKind) {
        return !aiDraft(tagKind);
    }

    /**
     * True when a line reaches the calendar: never an AI draft or a verdict waiting for a second check, and a high-risk
     * duty only once an editor checked it.
     */
    public static boolean inCalendar(String tagKind, String dutyType, boolean penalisedTheme) {
        if (aiDraft(tagKind) || secondCheckPending(tagKind)) return false;
        return !(SourceTag.Kind.AUTO_CHECKED.name().equals(tagKind) && highRisk(dutyType, penalisedTheme));
    }

    /** True when a duty is listed in the weekly email. */
    public static boolean inDigest(String tagKind) {
        return !aiDraft(tagKind);
    }

    /** "3 lines left out: AI drafts that no automatic check has passed." or the line for none. */
    public static String leftOutLine(int aiDrafts, int highRisk) {
        if (aiDrafts == 0 && highRisk == 0) return "No lines left out.";
        StringBuilder b = new StringBuilder();
        if (aiDrafts > 0) b.append(lines(aiDrafts)).append(" left out: ").append(AI_DRAFT_REASON).append('.');
        if (highRisk > 0) {
            if (b.length() > 0) b.append(' ');
            b.append(lines(highRisk)).append(" left out: ").append(HIGH_RISK_REASON).append('.');
        }
        return b.toString();
    }

    private static String lines(int n) {
        return String.format(java.util.Locale.ENGLISH, "%,d %s", n, n == 1 ? "line" : "lines");
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(75)
    public static final class Description extends PartDescription {
        public Description() {
            super("export-gate", "What leaves the app",
                    "The CSV download, the calendar file and the weekly email.",
                    List.of(
                            "An AI draft that no automatic check has passed is left out of the CSV, the calendar and the weekly email, whatever the request asks for.",
                            "A line that passed every automatic check is exported with the label \"Passed automatic checks · not read by a person\".",
                            "The calendar holds a return, a prohibition, a board approval or a duty on a theme RBI has penalised only once an editor has checked it.",
                            "A line whose editor's verdict waits for a second editor is left out of the calendar until the second check passes; the CSV labels it \"Edited, second check pending\" or \"Checked once, second check pending\".",
                            "The CSV's first line and the calendar's description say how many lines were left out and why; the weekly email says how many AI drafts due in its 30 days were left out."),
                    List.of(
                            "A duty left out of the calendar is still on the Obligations page and in the CSV with its label.",
                            "Whether a duty is high risk follows its duty type, which our rules or the AI may have set wrongly until an editor sorts it."));
        }
    }
}
