package com.eqomply.rbisimplify.obligation;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Checks that a quote is RBI's own words: found, after tidying spacing and quote marks, in the text of the paragraphs
 * it cites. Words left out with "…" are allowed as long as the pieces appear in order. Pure.
 */
public final class QuoteVerifier {
    private QuoteVerifier() {}

    public enum Result {
        /** Found word for word in the cited text. */
        VERIFIED,
        /** The cited text is there and the quote is not in it. */
        NOT_FOUND,
        /** There is no quote. */
        NO_QUOTE,
        /** The cited paragraphs' text is not stored yet, so the quote cannot be checked. */
        NO_SOURCE
    }

    private static final String ELLIPSIS = "...";
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern EDGE_QUOTES = Pattern.compile("^[\"'\\s]+|[\"'\\s]+$");
    private static final Pattern LEADING_NUMBER = Pattern.compile("^\\(?\\d+[A-Z]?(?:\\.\\d+)*[.)]?\\s+|^\\([a-z]{1,4}\\)\\s+");
    /** A quote must hold at least one piece this long: shorter ones are too common to prove anything on their own. */
    private static final int MIN_PIECE = 4;

    public static Result verify(String quote, List<String> sources) {
        String q = normalise(quote);
        if (q.isEmpty()) return Result.NO_QUOTE;
        String text = normalise(String.join(" ", sources == null ? List.of() : sources));
        if (text.isEmpty()) return Result.NO_SOURCE;
        if (foundInOrder(q, text)) return Result.VERIFIED;
        String withoutNumber = LEADING_NUMBER.matcher(q).replaceFirst("");
        return !withoutNumber.equals(q) && foundInOrder(withoutNumber, text) ? Result.VERIFIED : Result.NOT_FOUND;
    }

    /**
     * {@link #verify} without regard to letter case, for a short wording such as when a duty is due: "Within 14 days"
     * copied from "within 14 days" is still RBI's words.
     */
    public static Result verifyIgnoringCase(String wording, List<String> sources) {
        return verify(lower(wording), sources == null ? null : sources.stream().map(QuoteVerifier::lower).toList());
    }

    private static String lower(String s) { return s == null ? null : s.toLowerCase(java.util.Locale.ROOT); }

    /** Spacing, curly quotes, dashes and ellipses made uniform; quote marks and "…" at either end dropped. */
    static String normalise(String s) {
        if (s == null) return "";
        String t = s.replace('\u00a0', ' ')
                .replace('\u201c', '"').replace('\u201d', '"').replace('\u201e', '"')
                .replace('\u2018', '\'').replace('\u2019', '\'').replace('\u201a', '\'')
                .replace('\u2013', '-').replace('\u2014', '-').replace('\u2011', '-')
                .replace("\u2026", ELLIPSIS);
        t = SPACES.matcher(t).replaceAll(" ").strip();
        String before;
        do {
            before = t;
            t = EDGE_QUOTES.matcher(t).replaceAll("");
            if (t.startsWith(ELLIPSIS)) t = t.substring(ELLIPSIS.length());
            if (t.endsWith(ELLIPSIS)) t = t.substring(0, t.length() - ELLIPSIS.length());
            t = t.strip();
        } while (!t.equals(before));
        return t;
    }

    private static boolean foundInOrder(String quote, String text) {
        // Every piece between "…" must be found, short ones too: dropping a short piece such as "not" changes the meaning.
        List<String> pieces = new ArrayList<>();
        for (String p : quote.split(Pattern.quote(ELLIPSIS))) {
            String piece = EDGE_QUOTES.matcher(p).replaceAll("").strip();
            if (!piece.isEmpty()) pieces.add(piece);
        }
        if (pieces.stream().noneMatch(p -> p.length() >= MIN_PIECE)) return false;
        int from = 0;
        for (String piece : pieces) {
            int at = text.indexOf(piece, from);
            if (at < 0) return false;
            from = at + piece.length();
        }
        return true;
    }
}
