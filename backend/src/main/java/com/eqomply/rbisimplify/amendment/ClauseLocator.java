package com.eqomply.rbisimplify.amendment;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds a part of a paragraph's text, as an amendment names it: "clause (b)", "sub-clause (ii) of clause (a)",
 * "sub-paragraph (3)", "proviso", "second proviso", "Explanation", "Explanation 1". A clause runs from its marker
 * ("(b)") to the next clause of the same series ("(c)"), or to a proviso or Explanation that starts a line, or to the
 * end. Only markers that start a line or follow a colon, semicolon or dash count, so "(b)" cited inside a sentence is
 * not taken for the clause. The clauses are read with {@link com.eqomply.rbisimplify.obligation.ClauseSpans} first, the
 * same reading duties' addresses use; this class's own looser search is kept only for a part ClauseSpans can't place
 * (a marker out of its series, for instance). Pure.
 */
public final class ClauseLocator {
    private ClauseLocator() {}

    /** Where a part sits: characters {@code start} (inclusive) to {@code end} (exclusive). */
    public record Span(int start, int end) {}

    private static final Pattern STEP = Pattern.compile("(sub-clause|clause|sub-paragraph|item|sub-item)\\s*\\(([0-9A-Za-z]{1,5})\\)", Pattern.CASE_INSENSITIVE);
    private static final Pattern PROVISO_START = Pattern.compile("\\bProvided\\s+(?:further\\s+|also\\s+|however\\s+)?that\\b");
    private static final Pattern EXPLANATION_START = Pattern.compile("\\bExplanation(?:\\s*[-\u2013\u2014]?\\s*(\\d{1,2}|[IVX]{1,4}))?\\s*[:.\u2013\u2014-]");
    private static final List<String> ORDINALS = List.of("first", "second", "third", "fourth", "fifth");

    /** The span of {@code part} in {@code body}, or null when it isn't there. A null part is the whole body. */
    public static Span locate(String body, String part) {
        if (body == null) return null;
        if (part == null) return new Span(0, body.length());
        String spanLabel = com.eqomply.rbisimplify.obligation.ClauseSpans.fromPart(part);
        if (spanLabel != null) {
            var found = com.eqomply.rbisimplify.obligation.ClauseSpans.find(com.eqomply.rbisimplify.obligation.ClauseSpans.of(body), spanLabel);
            if (found != null) return new Span(found.start(), found.end());
        }
        String p = part.strip();
        String lower = p.toLowerCase(Locale.ROOT);
        if (lower.endsWith("proviso")) {
            String ord = lower.equals("proviso") ? "first" : lower.substring(0, lower.indexOf(' '));
            int nth = ORDINALS.indexOf(ord) + 1;
            return nth <= 0 ? null : proviso(body, nth);
        }
        if (lower.startsWith("explanation")) {
            String label = p.length() > "Explanation".length() ? p.substring("Explanation".length()).strip() : null;
            return explanation(body, label);
        }
        List<String> labels = new ArrayList<>();
        Matcher m = STEP.matcher(p);
        while (m.find()) labels.add(m.group(2));
        if (labels.isEmpty()) return null;
        // "sub-clause (ii) of clause (a)": the outer one is named last.
        java.util.Collections.reverse(labels);
        Span region = new Span(0, body.length());
        for (String label : labels) {
            region = clause(body, region, label);
            if (region == null) return null;
        }
        return region;
    }

    private static Span clause(String body, Span region, String label) {
        int start = marker(body, region.start(), region.end(), label);
        if (start < 0) return null;
        int end = region.end();
        for (String next : nextLabels(label)) {
            int at = marker(body, start + label.length() + 2, region.end(), next);
            if (at >= 0 && at < end) end = at;
        }
        Matcher pr = PROVISO_START.matcher(body).region(start, end);
        while (pr.find()) if (lineStart(body, pr.start())) { end = pr.start(); break; }
        Matcher ex = EXPLANATION_START.matcher(body).region(start, end);
        while (ex.find()) if (lineStart(body, ex.start())) { end = Math.min(end, ex.start()); break; }
        return trim(body, start, end);
    }

    /** The first "(label)" in [from, to) that starts a line or follows ":", ";", a dash or "and"/"or" at a line end. */
    private static int marker(String body, int from, int to, String label) {
        String m = "(" + label + ")";
        int at = body.indexOf(m, from);
        while (at >= 0 && at < to) {
            if (boundary(body, at)) return at;
            at = body.indexOf(m, at + 1);
        }
        return -1;
    }

    private static boolean boundary(String body, int at) {
        int i = at - 1;
        while (i >= 0 && (body.charAt(i) == ' ' || body.charAt(i) == '\t')) i--;
        if (i < 0) return true;
        char c = body.charAt(i);
        return c == '\n' || c == ':' || c == ';' || c == '-' || c == '\u2013' || c == '\u2014' || c == ',' || c == '.';
    }

    private static boolean lineStart(String body, int at) {
        int i = at - 1;
        while (i >= 0 && (body.charAt(i) == ' ' || body.charAt(i) == '\t')) i--;
        return i < 0 || body.charAt(i) == '\n' || body.charAt(i) == ':' || body.charAt(i) == '.' || body.charAt(i) == ';';
    }

    /** The labels that can follow: "(c)" after "(b)", "(iii)" after "(ii)", "(4)" after "(3)"; both for "(i)", "(v)", "(x)". */
    static List<String> nextLabels(String label) {
        List<String> out = new ArrayList<>();
        if (label.matches("\\d+")) { out.add(Integer.toString(Integer.parseInt(label) + 1)); return out; }
        String l = label.toLowerCase(Locale.ROOT);
        int roman = roman(l);
        if (roman > 0) out.add(toRoman(roman + 1));
        if (l.length() == 1 && l.charAt(0) < 'z') out.add(String.valueOf((char) (l.charAt(0) + 1)));
        if (roman == 0 && l.length() == 2 && l.charAt(0) == l.charAt(1)) out.add(String.valueOf((char) (l.charAt(0) + 1)).repeat(2));
        if (Character.isUpperCase(label.charAt(0))) out.replaceAll(s -> s.toUpperCase(Locale.ROOT));
        return out;
    }

    private static int roman(String s) {
        if (!s.matches("[ivxl]+")) return 0;
        int total = 0, prev = 0;
        for (int i = s.length() - 1; i >= 0; i--) {
            int v = switch (s.charAt(i)) { case 'i' -> 1; case 'v' -> 5; case 'x' -> 10; default -> 50; };
            total += v < prev ? -v : v;
            prev = Math.max(prev, v);
        }
        return toRoman(total).equals(s) ? total : 0;
    }

    private static String toRoman(int n) {
        String[] r = {"l", "xl", "x", "ix", "v", "iv", "i"};
        int[] v = {50, 40, 10, 9, 5, 4, 1};
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < v.length; i++) while (n >= v[i]) { b.append(r[i]); n -= v[i]; }
        return b.toString();
    }

    private static Span proviso(String body, int nth) {
        Matcher m = PROVISO_START.matcher(body);
        List<Integer> starts = new ArrayList<>();
        while (m.find()) starts.add(m.start());
        if (starts.size() < nth) return null;
        int start = starts.get(nth - 1);
        int end = nth < starts.size() ? starts.get(nth) : body.length();
        Matcher ex = EXPLANATION_START.matcher(body).region(start, end);
        if (ex.find()) end = ex.start();
        return trim(body, start, end);
    }

    private static Span explanation(String body, String label) {
        Matcher m = EXPLANATION_START.matcher(body);
        while (m.find()) {
            String got = m.group(1);
            if (label == null || label.equalsIgnoreCase(got)) {
                int start = m.start();
                Matcher next = EXPLANATION_START.matcher(body);
                int end = body.length();
                if (next.find(m.end())) end = next.start();
                return trim(body, start, end);
            }
        }
        return null;
    }

    private static Span trim(String body, int start, int end) {
        while (end > start && Character.isWhitespace(body.charAt(end - 1))) end--;
        return new Span(start, end);
    }
}
