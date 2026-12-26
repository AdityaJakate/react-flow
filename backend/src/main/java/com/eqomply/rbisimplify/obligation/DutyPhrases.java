package com.eqomply.rbisimplify.obligation;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The one set of phrases that say a duty needs the Board's approval or a report to RBI, shared by the impact note
 * and {@link DutyClassifier}. Each finder returns the words that matched, so a reader can see why. This is a word
 * match, not RBI's determination.
 */
public final class DutyPhrases {
    private DutyPhrases() {}

    private static final String RBI = "(?:the\\s+)?(?:Reserve\\s+Bank(?:\\s+of\\s+India)?|RBI)";

    /**
     * Words that ask for the Board's approval, with a capital B so "on board" is not read as the Board. A bare mention
     * of the Board ("report to the Board") is oversight, not approval, so it doesn't count. Longer phrases first.
     */
    private static final List<Pattern> BOARD = List.of(
            Pattern.compile("approved\\s+by\\s+(?:the\\s+|its\\s+)?Board(?:\\s+of\\s+Directors)?"),
            Pattern.compile("(?:prior\\s+)?approval\\s+of\\s+(?:the\\s+|its\\s+)?Board(?:\\s+of\\s+Directors)?"),
            Pattern.compile("Board[- ]approved"),
            Pattern.compile("Board\\s+approval"),
            Pattern.compile("Board\\s+(?:shall|must|should|will)\\s+approve"));

    private static final int CI = Pattern.CASE_INSENSITIVE;
    /** Words that send something to RBI by name. */
    private static final List<Pattern> TO_RBI = List.of(
            Pattern.compile("\\breport(?:s|ed|ing)?\\b[^.;]{0,80}?\\bto\\s+" + RBI + "\\b", CI),
            Pattern.compile("\\bsubmit\\w*\\b[^.;]*?\\bto\\s+" + RBI + "\\b", CI),
            Pattern.compile("\\b(?:inform|intimate|notify)\\w*\\s+" + RBI + "\\b", CI),
            // "Send RBI the details", not "Send RBI's regional office ..." (that names where, and is read below).
            Pattern.compile("\\b(?:send|sends|give|gives|furnish\\w*|forward\\w*)\\s+" + RBI + "\\b(?!['’]s)", CI),
            Pattern.compile("\\b(?:send|furnish|forward)\\w*\\b[^.;]{0,80}?\\bto\\s+" + RBI + "\\b", CI));
    /** Filing a return without naming who gets it: read as RBI's unless the duty names only another regulator. */
    private static final Pattern FILE_RETURN = Pattern.compile("\\b(?:file|submit|furnish|send)\\w*\\b[^.;]*?\\breturns?\\b", CI);
    /** A return (the noun) to RBI; "Return the licence to RBI" is handing something back, not a report. */
    private static final Pattern RETURN_TO_RBI = Pattern.compile(
            "\\breturns?\\b(?!\\s+(?:the|its|a|an|any|all|their|such)\\b)[^.;]*?\\b(?:to|with)\\s+" + RBI + "\\b", CI);
    private static final Pattern RBI_NAMED = Pattern.compile("\\b(?:Reserve\\s+Bank|RBI)\\b", CI);
    /** Returns from cooperative and rural banks go to NABARD, from HFCs to NHB: not a report to RBI. */
    private static final Pattern OTHER_REGULATOR = Pattern.compile("\\b(?:NABARD|NHB|SEBI|IRDAI?|PFRDA)\\b");

    /** The words that show a need for the Board's approval, if any of the texts has them. */
    public static Optional<String> boardApproval(String... texts) {
        return first(BOARD, texts);
    }

    /** The words that show a report or return to RBI, if any of the texts has them. */
    public static Optional<String> reportingToRbi(String... texts) {
        Optional<String> named = first(TO_RBI, texts);
        if (named.isPresent()) return named;
        if (!namesOnlyAnotherRegulator(texts)) {
            Optional<String> filed = first(List.of(FILE_RETURN), texts);
            if (filed.isPresent()) return filed;
        }
        return first(List.of(RETURN_TO_RBI), texts);
    }

    private static boolean namesOnlyAnotherRegulator(String... texts) {
        return anyFinds(OTHER_REGULATOR, texts) && !anyFinds(RBI_NAMED, texts);
    }

    static boolean anyFinds(Pattern p, String... texts) {
        for (String t : texts) if (t != null && p.matcher(t).find()) return true;
        return false;
    }

    static Optional<String> first(List<Pattern> patterns, String... texts) {
        for (Pattern p : patterns)
            for (String t : texts) {
                if (t == null) continue;
                Matcher m = p.matcher(t);
                if (m.find()) return Optional.of(m.group());
            }
        return Optional.empty();
    }
}
