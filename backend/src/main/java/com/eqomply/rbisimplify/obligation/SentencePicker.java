package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Picks the one sentence or clause of a paragraph that sets a duty, so the quote shown beside the duty is that
 * sentence rather than the whole paragraph. The paragraph is split the way RBI writes: sentences, list items such as
 * "(a)" and "(i)", items separated by ";", and lines. Each piece scores by how many of the duty's own words (title and
 * plain line) it holds, plus a little for duty words (shall, should, must, required, not). The best piece wins, the
 * first on a tie; a following "Provided that ..." sentence stays with it. Pure.
 */
public final class SentencePicker {
    private SentencePicker() {}

    static final double DUTY_WORD_BONUS = 0.2;
    static final double NOT_BONUS = 0.1;
    /** A little for a piece whose own words are mostly the duty's, so the shorter of two equally good pieces wins. */
    static final double PRECISION_WEIGHT = 0.1;

    private static final Set<String> ABBREVIATIONS = Set.of("rs", "no", "nos", "i.e", "e.g", "viz", "etc", "sr", "para", "paras",
            "ltd", "co", "govt", "dr", "mr", "mrs", "ms", "st", "vol", "sec", "cl", "w.e.f", "pvt", "inc", "ref", "dt", "sl", "u/s",
            "art", "fig", "approx", "dept", "min", "max", "nbfc", "rbi", "ch");
    private static final Set<String> STOP = Set.of("a", "an", "the", "of", "to", "in", "on", "for", "and", "or", "by", "with", "be",
            "is", "are", "as", "at", "it", "its", "this", "that", "these", "those", "from", "any", "all", "such", "their", "they",
            "them", "has", "have", "had", "will", "was", "were", "which", "who", "if", "than", "into", "under", "per", "each", "other",
            "also", "so", "do", "does", "not", "shall", "should", "must", "may", "can");
    private static final Pattern DUTY_WORD = Pattern.compile("\\b(shall|should|must|required to|is required|are required)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern NOT_WORD = Pattern.compile("\\b(not|no|never|prohibited)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PROVISO = Pattern.compile("^provided\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern MARKER = Pattern.compile("^\\((?:[a-z]{1,3}|[ivxl]{1,6}|\\d{1,2}|[A-Z])\\)\\s");

    /**
     * The span of the sentence that sets the duty, or null when the paragraph has no text.
     *
     * @param aiQuote the AI's own quote: used when it is found word for word in the paragraph (then a following proviso is
     *                added as usual); may be null
     * @param within  only pieces that overlap this span may be picked, such as where an older stored quote sits; null for any
     */
    public static QuoteSpan pick(String body, String title, String plain, String aiQuote, QuoteSpan within) {
        Picked p = pickScored(body, title, plain, aiQuote, within);
        return p == null ? null : p.span();
    }

    /** A picked span and its score; {@code fromAi} when it is the AI's own quote, found word for word. */
    public record Picked(QuoteSpan span, double score, boolean fromAi) {}

    /** {@link #pick} with the winning score, so the best sentence of several paragraphs can be chosen. */
    public static Picked pickScored(String body, String title, String plain, String aiQuote, QuoteSpan within) {
        if (body == null || body.isBlank()) return null;
        List<QuoteSpan> units = units(body);
        if (units.isEmpty()) return null;
        QuoteSpan ai = aiQuote == null ? null : QuoteSpan.find(body, aiQuote);
        if (ai != null && (within == null || overlaps(ai, within))) return new Picked(withProviso(ai, units, body), Double.MAX_VALUE, true);
        Set<String> want = words(Objects.toString(title, "") + " " + Objects.toString(plain, ""));
        int best = -1;
        double bestScore = -1;
        for (int i = 0; i < units.size(); i++) {
            QuoteSpan u = units.get(i);
            if (within != null && !overlaps(u, within)) continue;
            double s = score(u.in(body), want);
            if (s > bestScore) { bestScore = s; best = i; }
        }
        if (best < 0) return null;
        return new Picked(withProviso(units.get(best), units, body), bestScore, false);
    }

    /** {@link #pick} with no AI quote and no limit. */
    public static QuoteSpan pick(String body, String title, String plain) {
        return pick(body, title, plain, null, null);
    }

    static double score(String text, Set<String> want) {
        Set<String> have = words(text);
        double overlap = 0;
        if (!want.isEmpty() && !have.isEmpty()) {
            int both = 0;
            for (String w : want) if (have.contains(w)) both++;
            overlap = (double) both / want.size() + PRECISION_WEIGHT * both / have.size();
        }
        double bonus = (DUTY_WORD.matcher(text).find() ? DUTY_WORD_BONUS : 0) + (NOT_WORD.matcher(text).find() ? NOT_BONUS : 0);
        return overlap + bonus;
    }

    /** The span stretched over the "Provided that ..." pieces straight after it. */
    private static QuoteSpan withProviso(QuoteSpan span, List<QuoteSpan> units, String body) {
        int end = span.end();
        for (QuoteSpan u : units) {
            if (u.start() < end) continue;
            if (!body.substring(end, u.start()).isBlank()) break;
            if (!PROVISO.matcher(u.in(body)).find()) break;
            end = u.end();
        }
        return new QuoteSpan(span.start(), end);
    }

    private static boolean overlaps(QuoteSpan a, QuoteSpan b) {
        return a.start() < b.end() && b.start() < a.end();
    }

    /**
     * The paragraph's pieces in order, each trimmed of spacing: split after a sentence's full stop (not after "Rs.",
     * "i.e." or an initial), after ";", after ":" when a list item such as "(a)" follows, and at line breaks.
     */
    public static List<QuoteSpan> units(String body) {
        List<Integer> cuts = new ArrayList<>();
        int n = body.length();
        for (int i = 0; i < n; i++) {
            char c = body.charAt(i);
            if (c == '\n') { cuts.add(i + 1); continue; }
            if (i + 1 >= n || !Character.isWhitespace(body.charAt(i + 1))) continue;
            int next = nextNonSpace(body, i + 1);
            if (next >= n) continue;
            if (c == ';') cuts.add(next);
            else if (c == ':' && MARKER.matcher(body.substring(next, Math.min(n, next + 10))).find()) cuts.add(next);
            else if ((c == '.' || c == '?' || c == '!') && startsSentence(body.charAt(next)) && !abbreviation(body, i)) cuts.add(next);
        }
        List<QuoteSpan> out = new ArrayList<>();
        int from = 0;
        cuts.add(n);
        for (int cut : cuts) {
            if (cut <= from) continue;
            int s = from, e = cut;
            while (s < e && Character.isWhitespace(body.charAt(s))) s++;
            while (e > s && Character.isWhitespace(body.charAt(e - 1))) e--;
            if (e > s && body.substring(s, e).chars().filter(Character::isLetterOrDigit).count() >= 3) out.add(new QuoteSpan(s, e));
            from = cut;
        }
        return out;
    }

    private static int nextNonSpace(String s, int i) {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        return i;
    }

    private static boolean startsSentence(char c) {
        return Character.isUpperCase(c) || Character.isDigit(c) || c == '(' || c == '"' || c == '\u201c' || c == '\'' || c == '\u2018';
    }

    /** True when the full stop at {@code dot} ends "Rs.", "i.e.", "No." or a one-letter initial rather than a sentence. */
    private static boolean abbreviation(String s, int dot) {
        if (s.charAt(dot) != '.') return false;
        int b = dot;
        while (b > 0 && !Character.isWhitespace(s.charAt(b - 1)) && s.charAt(b - 1) != '(') b--;
        String word = s.substring(b, dot).toLowerCase(Locale.ROOT);
        return word.length() == 1 && Character.isLetter(word.charAt(0)) || ABBREVIATIONS.contains(word);
    }

    /** Content words, lower case, with plural and tense endings taken off. */
    public static Set<String> words(String text) {
        Set<String> out = new HashSet<>();
        for (String w : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (w.length() < 2 || STOP.contains(w)) continue;
            out.add(stem(w));
        }
        return out;
    }

    static String stem(String w) {
        if (w.length() > 5 && w.endsWith("ing")) return w.substring(0, w.length() - 3);
        if (w.length() > 4 && w.endsWith("ied")) return w.substring(0, w.length() - 3) + "y";
        if (w.length() > 4 && w.endsWith("ies")) return w.substring(0, w.length() - 3) + "y";
        if (w.length() > 4 && w.endsWith("ed")) return w.substring(0, w.length() - 2);
        if (w.length() > 4 && w.endsWith("es") && !w.endsWith("ses")) return w.substring(0, w.length() - 2);
        if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss")) return w.substring(0, w.length() - 1);
        return w;
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(36)
    public static final class Description extends PartDescription {
        public Description() {
            super("sentence-picker", "Exact sentence picker",
                    "Simplify with AI, and the re-anchor job that moves older quotes to their exact sentence.",
                    List.of(
                            "The quote beside a duty is the one sentence or clause of the cited paragraph that sets it, not the whole paragraph.",
                            "The paragraph is split after each sentence's full stop, after \";\", before a list item such as \"(a)\" or \"(i)\" that follows a colon, and at line breaks. A full stop after \"Rs.\", \"No.\", \"i.e.\" or a single letter does not end a sentence.",
                            "Each piece scores by the share of the duty's own words (its title and plain line) that it holds, plus a tenth of the share of its own words that are the duty's, plus 0.2 when it says shall, should, must or required, and 0.1 when it says not.",
                            "The best piece is the quote; on a tie the earlier piece wins.",
                            "A \"Provided that ...\" sentence straight after the chosen one is kept with it.",
                            "When the AI gives its own quote and that quote is found word for word in the paragraph, it is used instead.",
                            "The quote is stored with where it starts and ends in the paragraph and a fingerprint (SHA-256) of the paragraph's text, so a later change to RBI's text is noticed."),
                    List.of(
                            "It matches words, not meaning: a sentence that repeats the duty's words but sets a different duty can win.",
                            "A duty spread over several sentences gets only the best one (and its proviso).",
                            "An abbreviation it doesn't know, followed by a capital letter, can split a sentence in two."));
        }
    }
}
