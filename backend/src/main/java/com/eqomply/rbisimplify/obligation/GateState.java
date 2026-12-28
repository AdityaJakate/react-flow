package com.eqomply.rbisimplify.obligation;

import java.util.ArrayList;
import java.util.List;

/**
 * Whether the register is trusted enough for the weekly email, and the one line exports print about it. The gate is
 * met when no duty of a document that no longer applies is in the register, every quote shown is RBI's text (none
 * shown unverified, none stored that the cited text lacks), under 5% of duties are undated, no AI duty's citation fits
 * several chapters and no AI quote waits for the re-anchor job. Documents whose AI reading stopped at 25 duties are
 * only reported for now (phase 2 adds them to the gate). Pure.
 *
 * @param reasons why the gate is not met, one plain sentence each; empty when it is met
 * @param line    "This register is still being checked: …" or the met line
 */
public record GateState(boolean met, List<String> reasons, String line) {
    public static final String MET_LINE = "Every check on this register is met: no withdrawn items, every quote shown is RBI's text "
            + "and under 5% of duties are undated.";
    static final String UNMET_PREFIX = "This register is still being checked: ";

    public static GateState of(TrustGate.Metrics m) {
        List<String> reasons = new ArrayList<>();
        List<String> brief = new ArrayList<>();
        if (!m.undatedOnTarget()) {
            String p = percent(m.undatedPercent()) + "% of duties have no due date yet";
            brief.add(p);
            reasons.add(p + " (target under " + percent(m.undatedTargetPercent()) + "%).");
        }
        if (m.liveFromNotLiveDocuments() > 0) {
            String s = count(m.liveFromNotLiveDocuments(), "duty", "duties") + " of documents that no longer apply "
                    + (m.liveFromNotLiveDocuments() == 1 ? "is" : "are") + " still listed";
            brief.add(s);
            reasons.add(s + ".");
        }
        if (m.quotesShownNotVerified() > 0) {
            String s = count(m.quotesShownNotVerified(), "quote", "quotes") + " shown " + (m.quotesShownNotVerified() == 1 ? "is" : "are")
                    + " not checked against RBI's text";
            brief.add(s);
            reasons.add(s + ".");
        }
        if (!m.quotesNotInText().isEmpty()) {
            String s = count(m.quotesNotInText().size(), "stored quote", "stored quotes") + " cannot be found in RBI's text";
            brief.add(s);
            reasons.add(s + ".");
        }
        if (m.ambiguousCitations() > 0) {
            String s = count(m.ambiguousCitations(), "AI duty cites", "AI duties cite") + " a paragraph number used in more than one chapter";
            brief.add(s);
            reasons.add(s + ".");
        }
        if (m.hiddenQuotesAwaitingReanchor() > 0) {
            String s = count(m.hiddenQuotesAwaitingReanchor(), "AI quote is", "AI quotes are") + " hidden until the re-anchor job places "
                    + (m.hiddenQuotesAwaitingReanchor() == 1 ? "it" : "them");
            brief.add(s);
            reasons.add(s + ".");
        }
        if (reasons.isEmpty()) return new GateState(true, List.of(), MET_LINE);
        return new GateState(false, List.copyOf(reasons), UNMET_PREFIX + String.join("; ", brief) + ".");
    }

    private static String count(int n, String one, String many) {
        return n + " " + (n == 1 ? one : many);
    }

    /** 55.7 → "55.7", 12.0 → "12". */
    private static String percent(double p) {
        return p == Math.rint(p) ? String.valueOf((long) p) : String.valueOf(p);
    }
}
