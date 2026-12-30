package com.eqomply.rbisimplify.obligation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Where a quote sits in a paragraph's stored text: characters {@code start} (inclusive) to {@code end} (exclusive).
 * Pure.
 */
public record QuoteSpan(int start, int end) {
    public QuoteSpan {
        if (start < 0 || end < start) throw new IllegalArgumentException("A span runs from start to end: " + start + ", " + end);
    }

    /** The quoted words themselves. */
    public String in(String body) {
        return body.substring(start, end);
    }

    /** True when the span fits inside a text this long. */
    public boolean fits(String body) {
        return body != null && end <= body.length();
    }

    /**
     * Finds {@code quote} word for word in {@code body}, ignoring only differences of spacing, curly or straight quote
     * marks and dash kinds, and returns where it sits in the body as stored. Null when it isn't there, or when the quote
     * leaves words out with "…" (that is not one span).
     */
    public static QuoteSpan find(String body, String quote) {
        if (body == null || quote == null) return null;
        String q = edgeTrim(quote);
        if (q.isEmpty() || q.contains("…") || q.contains("...")) return null;
        int exact = body.indexOf(q);
        if (exact >= 0) return new QuoteSpan(exact, exact + q.length());
        Normalised nb = normalise(body);
        String nq = normalise(q).text;
        if (nq.isEmpty()) return null;
        int at = nb.text.indexOf(nq);
        if (at < 0) return null;
        return new QuoteSpan(nb.origin[at], nb.origin[at + nq.length() - 1] + 1);
    }

    /** SHA-256 of a paragraph's stored text, as 64 lower-case hex digits: what the span's offsets refer to. */
    public static String sha(String body) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(body.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Spacing and quote marks at the ends of an AI's quote are not RBI's words. */
    private static String edgeTrim(String s) {
        return s.strip().replaceAll("^[\"'\u201c\u201d\u2018\u2019]+|[\"'\u201c\u201d\u2018\u2019]+$", "").strip();
    }

    private record Normalised(String text, int[] origin) {}

    /** Uniform spacing, quote marks and dashes, keeping for each character where it came from in the original. */
    private static Normalised normalise(String s) {
        StringBuilder b = new StringBuilder(s.length());
        int[] origin = new int[s.length()];
        boolean space = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c) || c == '\u00a0') {
                if (!space && b.length() > 0) { origin[b.length()] = i; b.append(' '); }
                space = true;
                continue;
            }
            space = false;
            char n = switch (c) {
                case '\u201c', '\u201d', '\u201e' -> '"';
                case '\u2018', '\u2019', '\u201a' -> '\'';
                case '\u2013', '\u2014', '\u2011' -> '-';
                default -> c;
            };
            origin[b.length()] = i;
            b.append(n);
        }
        int len = b.length();
        if (len > 0 && b.charAt(len - 1) == ' ') len--;
        return new Normalised(b.substring(0, len), origin);
    }
}
