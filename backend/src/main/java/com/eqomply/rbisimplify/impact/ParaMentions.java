package com.eqomply.rbisimplify.impact;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Ties a comparison row to the document that made the change: does a text name any paragraph of the row's label?
 * "26, 27, 89 to 100" names 26, 27, 89 and 100; "101A to 101ZA" names 101A and 101ZA; "3(1)" names 3(1).
 */
public final class ParaMentions {
    private ParaMentions() {}

    private static final Pattern SEPARATOR = Pattern.compile("\\s*(?:,|;|&|\\band\\b|\\bto\\b|–|—)\\s*");

    /** The paragraph numbers a row label names. */
    public static List<String> labels(String rowPara) {
        List<String> out = new ArrayList<>();
        if (rowPara == null) return out;
        for (String part : SEPARATOR.split(rowPara.trim())) if (!part.isBlank()) out.add(part.trim());
        return out;
    }

    /** True when the text names one of the row's paragraphs as a whole word ("100" is not found in "100A" or "2100"). */
    public static boolean mentionedIn(String rowPara, String text) {
        if (text == null) return false;
        for (String label : labels(rowPara))
            if (Pattern.compile("(?<![\\w.])" + Pattern.quote(label) + "(?![\\w])").matcher(text).find()) return true;
        return false;
    }
}
