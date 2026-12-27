package com.eqomply.rbisimplify.impact;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Paragraph numbers in labels and in prose. Ties a comparison row to the document that made the change ("does a text
 * name any paragraph of the row's label?") and a stored paragraph to the rows and documents that change it.
 * "26, 27, 89 to 100" names 26, 27, 89 and 100 and covers 26, 27 and 89 to 100; "101A to 101ZA" covers 101C.
 */
public final class ParaMentions {
    private ParaMentions() {}

    private static final Pattern SEPARATOR = Pattern.compile("\\s*(?:,|;|&|\\band\\b|\\bto\\b|–|—)\\s*");
    private static final Pattern LIST_SEPARATOR = Pattern.compile("\\s*(?:,|;|&|\\band\\b)\\s*");
    private static final Pattern RANGE = Pattern.compile("\\s*(?:\\bto\\b|–|—)\\s*");
    /** A paragraph number: digits, an optional letter suffix (101ZA), optional sub-paragraphs (41(1)(a)). */
    private static final Pattern NUMBER = Pattern.compile("^(\\d+)([A-Z]*)((?:\\([0-9A-Z]+\\))*)$");
    private static final String TOKEN = "\\d+[A-Z]{0,3}(?:\\([0-9a-zA-Z]+\\))*";
    /** "paragraph 12", "paras 25, 26 and 30", "paragraphs 89 to 100", "para 41(1)". */
    private static final Pattern CITATION = Pattern.compile(
            "\\b(?:sub-)?para(?:graph)?s?\\.?\\s+(" + TOKEN + "(?:\\s*(?:,|&|\\band\\b|\\bto\\b|–|—)\\s*" + TOKEN + ")*)",
            Pattern.CASE_INSENSITIVE);
    /** "inserted after paragraph 60": paragraph 60 is where new text goes, not what changes. */
    private static final Pattern INSERTION_POINT = Pattern.compile("\\b(?:after|before)\\s+(?:the\\s+)?$", Pattern.CASE_INSENSITIVE);

    /** The paragraph numbers a row label names (the ends of a range, not what lies between). */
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

    /**
     * True when a label ("26, 27, 89 to 100", "101A to 101ZA", "41(1)") covers a stored paragraph number. A paragraph
     * and its own sub-paragraphs cover each other: "41" covers "41(1)" and "41(1)" covers "41".
     */
    public static boolean covers(String label, String paragraphNo) {
        if (label == null || paragraphNo == null) return false;
        String no = norm(paragraphNo);
        for (String item : LIST_SEPARATOR.split(label.trim())) {
            if (item.isBlank()) continue;
            String[] ends = RANGE.split(item.trim());
            if (ends.length == 2 ? inRange(norm(ends[0]), norm(ends[1]), no) : nested(norm(item), no)) return true;
        }
        return false;
    }

    /**
     * As {@link #covers}, but only when the label names the paragraph itself, a range holding it or a paragraph it sits
     * in: "41" and "41 to 45" cover "41(1)" wholly, while "41(1)" covers only part of "41".
     */
    public static boolean coversWhole(String label, String paragraphNo) {
        if (label == null || paragraphNo == null) return false;
        String no = norm(paragraphNo);
        for (String item : LIST_SEPARATOR.split(label.trim())) {
            if (item.isBlank()) continue;
            String[] ends = RANGE.split(item.trim());
            if (ends.length == 2 ? inRange(norm(ends[0]), norm(ends[1]), no) : within(norm(item), no)) return true;
        }
        return false;
    }

    /**
     * True when the text cites the paragraph in words ("paragraph 12", "paras 25, 26 and 30"). A bare number is not a
     * citation, and neither is an insertion point ("inserted after paragraph 60").
     */
    public static boolean citedIn(String text, String paragraphNo) {
        if (text == null || paragraphNo == null) return false;
        Matcher m = CITATION.matcher(text);
        while (m.find()) {
            String before = text.substring(Math.max(0, m.start() - 12), m.start());
            if (INSERTION_POINT.matcher(before).find()) continue;
            if (covers(m.group(1), paragraphNo)) return true;
        }
        return false;
    }

    private static boolean nested(String a, String b) {
        return within(a, b) || a.startsWith(b + "(");
    }

    /** {@code b} is {@code a} or one of its sub-paragraphs. */
    private static boolean within(String a, String b) {
        return a.equals(b) || b.startsWith(a + "(");
    }

    /** {@code no} lies between {@code from} and {@code to}, compared by number, then letter suffix (A < Z < ZA). */
    private static boolean inRange(String from, String to, String no) {
        Matcher f = NUMBER.matcher(from), t = NUMBER.matcher(to), n = NUMBER.matcher(no);
        if (!f.matches() || !t.matches() || !n.matches()) return nested(from, no) || nested(to, no);
        return compare(f, n) <= 0 && compare(n, t) <= 0;
    }

    private static int compare(Matcher a, Matcher b) {
        int byNumber = compareDigits(a.group(1), b.group(1));
        if (byNumber != 0) return byNumber;
        int byLength = Integer.compare(a.group(2).length(), b.group(2).length());
        return byLength != 0 ? byLength : a.group(2).compareTo(b.group(2));
    }

    /** Two runs of digits by value, however long ("2024010100000" in prose must not overflow an int). */
    private static int compareDigits(String a, String b) {
        String x = a.replaceFirst("^0+(?=\\d)", ""), y = b.replaceFirst("^0+(?=\\d)", "");
        return x.length() != y.length() ? Integer.compare(x.length(), y.length()) : x.compareTo(y);
    }

    private static String norm(String no) {
        return no.strip().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }
}
