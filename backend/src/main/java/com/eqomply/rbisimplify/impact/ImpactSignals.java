package com.eqomply.rbisimplify.impact;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Our reading of whether a duty needs the Board's approval or a report to RBI, from its own words. Each finder returns
 * the words that matched, so a reader can see why. This is a word match, not RBI's determination.
 */
public final class ImpactSignals {
    private ImpactSignals() {}

    private static final String RBI = "(?:the\\s+)?(?:Reserve\\s+Bank(?:\\s+of\\s+India)?|RBI)";

    /** "Board" with a capital B, so "on board" is not read as the Board; longer phrases first, to show them whole. */
    private static final List<Pattern> BOARD = List.of(
            Pattern.compile("approved\\s+by\\s+(?:the\\s+|its\\s+)?Board(?:\\s+of\\s+Directors)?"),
            Pattern.compile("Board[- ]approved"),
            Pattern.compile("Board\\s+of\\s+Directors"),
            Pattern.compile("\\bBoard\\b"));

    private static final int CI = Pattern.CASE_INSENSITIVE;
    private static final List<Pattern> REPORTING = List.of(
            Pattern.compile("\\breport(?:s|ed|ing)?\\b[^.;]{0,80}?\\bto\\s+" + RBI + "\\b", CI),
            Pattern.compile("\\bsubmit\\w*\\b[^.;]*?\\bto\\s+" + RBI + "\\b", CI),
            Pattern.compile("\\b(?:inform|intimate|notify)\\w*\\s+" + RBI + "\\b", CI),
            Pattern.compile("\\b(?:file|submit|furnish|send)\\w*\\b[^.;]*?\\breturns?\\b", CI),
            Pattern.compile("\\breturns?\\b[^.;]*?\\b(?:to|with)\\s+" + RBI + "\\b", CI));

    /** The words that show a need for the Board's approval, if any of the texts has them. */
    public static Optional<String> boardApproval(String... texts) {
        return first(BOARD, texts);
    }

    /** The words that show a report or return to RBI, if any of the texts has them. */
    public static Optional<String> reportingToRbi(String... texts) {
        return first(REPORTING, texts);
    }

    private static Optional<String> first(List<Pattern> patterns, String... texts) {
        for (Pattern p : patterns)
            for (String t : texts) {
                if (t == null) continue;
                Matcher m = p.matcher(t);
                if (m.find()) return Optional.of(m.group());
            }
        return Optional.empty();
    }
}
