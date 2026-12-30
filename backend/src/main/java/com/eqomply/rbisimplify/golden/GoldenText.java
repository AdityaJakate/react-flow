package com.eqomply.rbisimplify.golden;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How the scorer compares RBI's words and paragraph numbers, forgiving what copying changes and nothing else: spacing,
 * letter case, curly and straight quotes, dash kinds, footnote marks, "Rs." for "₹", and words left out with " ... ".
 * Pure.
 */
public final class GoldenText {
    private GoldenText() {}

    static final String GAP = "...";
    private static final Pattern SUPERSCRIPTS = Pattern.compile("[\\u00B9\\u00B2\\u00B3\\u2070-\\u209F]+");
    /** Footnote marks: "[12]", "*", "†", "‡". */
    private static final Pattern FOOTNOTES = Pattern.compile("\\[\\d{1,3}]|[*\\u2020\\u2021]");
    private static final Pattern QUOTES = Pattern.compile("[\"'`\\u2018\\u2019\\u201A\\u201B\\u201C\\u201D\\u201E\\u201F\\u2032\\u2033]");
    private static final Pattern DASHES = Pattern.compile("[\\u2010\\u2011\\u2012\\u2013\\u2014\\u2015\\u2212]");
    private static final Pattern RUPEES = Pattern.compile("\\b(?:rs\\.?|inr)\\s*(?=\\d)|₹\\s*");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern SPACED_PUNCT = Pattern.compile("\\s+([,.;:)])|([(])\\s+");
    private static final Pattern EDGES = Pattern.compile("^[\\s.,;:\\-]+|[\\s.,;:\\-]+$");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");
    /** A list marker at the start: "(a) ", "(iv) ", "1. ", "12A) ". */
    private static final Pattern LIST_MARKER = Pattern.compile("^(?:\\(\\s*[a-z0-9]{1,5}\\s*\\)|[a-z0-9]{1,4}[.)])\\s+");
    /** A list item's joining word at the end: "; and", ", or". */
    private static final Pattern TRAILING_JOIN = Pattern.compile("[;,]\\s*(?:and|or)$");

    /** The sentence leaves words out with "..." or "…". */
    public static boolean isFragment(String s) {
        return s != null && (s.contains(GAP) || s.contains("\u2026"));
    }

    /** Lower case, one kind of quote mark (none), dash and space, no footnote marks, "₹" for "Rs.", edges trimmed. */
    public static String normalise(String s) {
        if (s == null) return "";
        String t = SUPERSCRIPTS.matcher(s).replaceAll("");
        t = Normalizer.normalize(t, Normalizer.Form.NFKC).replace('\u00a0', ' ').replace("\u2026", GAP);
        t = FOOTNOTES.matcher(t).replaceAll("");
        t = QUOTES.matcher(t).replaceAll("");
        t = DASHES.matcher(t).replaceAll("-");
        t = t.toLowerCase(Locale.ROOT);
        t = RUPEES.matcher(t).replaceAll("₹");
        t = t.replace("per cent", "percent");
        t = SPACES.matcher(t).replaceAll(" ");
        t = SPACED_PUNCT.matcher(t).replaceAll("$1$2");
        return EDGES.matcher(t.strip()).replaceAll("");
    }

    /** The pieces between "..." of a normalised sentence; one piece when nothing is left out. */
    static List<String> pieces(String normalised) {
        List<String> out = new ArrayList<>();
        for (String p : normalised.split(Pattern.quote(GAP))) {
            String piece = EDGES.matcher(p.strip()).replaceAll("");
            if (!piece.isEmpty()) out.add(piece);
        }
        return out;
    }

    /** Every piece of {@code sentence} is in {@code text}, in order (both as they come; they are normalised here). */
    public static boolean containsInOrder(String text, String sentence) {
        String t = normalise(text);
        List<String> ps = pieces(normalise(sentence));
        if (t.isEmpty() || ps.isEmpty()) return false;
        int from = 0;
        for (String p : ps) {
            int at = t.indexOf(p, from);
            if (at < 0) return false;
            from = at + p.length();
        }
        return true;
    }

    /**
     * The quote is exactly the sentence: equal once normalised and stripped of a leading list marker and a trailing
     * "; and" / "; or". For a sentence with words left out: the quote starts with its first piece, ends with its last,
     * and holds every piece in order.
     */
    public static boolean sameSpan(String quote, String sentence) {
        String q = bare(normalise(quote));
        if (q.isEmpty()) return false;
        if (!isFragment(sentence)) return q.equals(bare(normalise(sentence)));
        List<String> ps = pieces(normalise(sentence));
        if (ps.isEmpty()) return false;
        String first = bare(ps.get(0)), last = bare(ps.get(ps.size() - 1));
        return q.startsWith(first) && q.endsWith(last) && containsInOrder(q, sentence);
    }

    private static String bare(String normalised) {
        String t = normalised, before;
        do {
            before = t;
            t = LIST_MARKER.matcher(t).replaceFirst("");
            t = TRAILING_JOIN.matcher(t).replaceFirst("");
            t = EDGES.matcher(t).replaceAll("");
        } while (!t.equals(before));
        return t;
    }

    /** The words of a text, normalised, "..." and punctuation left out. */
    public static Set<String> tokens(String... texts) {
        Set<String> out = new HashSet<>();
        for (String s : texts) {
            Matcher m = WORD.matcher(normalise(s));
            while (m.find()) out.add(m.group());
        }
        return out;
    }

    /** Shared words over all words; 0 when both are empty. */
    public static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() && b.isEmpty()) return 0;
        Set<String> union = new HashSet<>(a);
        union.addAll(b);
        int both = 0;
        for (String w : a) if (b.contains(w)) both++;
        return (double) both / union.size();
    }

    // ---- paragraph numbers ---------------------------------------------------------------------------------------

    /** A paragraph address: chapter (roman, upper case) or null, number ("5", "5.1", "13A"), and sub-clauses ("2", "a", "iv"). */
    record Address(String chapter, String number, List<String> clauses) {}

    private static final Pattern PARA_WORDS = Pattern.compile("(?i)\\b(?:paragraph|para|clause|sub-paragraph)\\.?\\s*");
    private static final Pattern CHAPTER_THEN_NUMBER = Pattern.compile(
            "(?i)^\\s*(?:ch(?:apter)?\\.?\\s*)?([ivxlc]+)\\s*(?:[/\\-:,]\\s*|\\s+)(?=\\d)");
    private static final Pattern NUMBER = Pattern.compile("^(\\d+[A-Za-z]?(?:\\.\\d+[A-Za-z]?)*)\\.?");
    private static final Pattern CLAUSE = Pattern.compile("\\(\\s*([A-Za-z0-9]{1,6})\\s*\\)");

    /** Drops the parts in brackets that start "para", e.g. "3(2) (para 6)" or "3(3)(i) (para 8(7))": a note, not the address. */
    static String withoutParaNotes(String s) {
        StringBuilder b = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            if (s.charAt(i) == '(' && s.regionMatches(true, i + 1, "para", 0, 4)) {
                int depth = 0, j = i;
                for (; j < s.length(); j++) {
                    if (s.charAt(j) == '(') depth++;
                    else if (s.charAt(j) == ')' && --depth == 0) break;
                }
                i = j + 1;
                continue;
            }
            b.append(s.charAt(i++));
        }
        return b.toString();
    }

    /** One cited place, e.g. "IV/2", "Ch IV, 2(1)(b)", "5.1(ii)", "13A". Null when it names no number. */
    static Address address(String chapter, String paraAndClause) {
        if (paraAndClause == null) return null;
        String s = withoutParaNotes(paraAndClause).strip();
        String ch = chapter == null || chapter.isBlank() ? null : chapter.strip().toUpperCase(Locale.ROOT);
        Matcher c = CHAPTER_THEN_NUMBER.matcher(s);
        if (c.find()) {
            if (ch == null) ch = c.group(1).toUpperCase(Locale.ROOT);
            s = s.substring(c.end());
        }
        s = PARA_WORDS.matcher(s).replaceAll("").strip();
        Matcher n = NUMBER.matcher(s);
        if (!n.find()) return null;
        String number = n.group(1).toUpperCase(Locale.ROOT);
        List<String> clauses = new ArrayList<>();
        Matcher cl = CLAUSE.matcher(s.substring(n.end()));
        while (cl.find()) clauses.add(cl.group(1).toLowerCase(Locale.ROOT));
        return new Address(ch, number, clauses);
    }

    /** The gold duty's place: its chapter, its paragraph and its clause together. */
    static Address goldAddress(String chapter, String para, String clause) {
        String joined = Objects.toString(para, "") + (clause == null ? "" : " " + clause);
        return address(chapter, joined);
    }

    /** A stored citation's places: "6(2), 6(3)" is two. */
    static List<Address> storedAddresses(String citation) {
        List<Address> out = new ArrayList<>();
        if (citation == null) return out;
        for (String part : withoutParaNotes(citation).split("[,;]|\\band\\b")) {
            Address a = address(null, part);
            if (a != null) out.add(a);
        }
        return out;
    }

    /**
     * The same paragraph: same number; same chapter when both name one; and one's sub-clauses start the other's, so
     * "6" fits "6(2)" and "6(2)(a)" fits "6(2)", but "6(2)" doesn't fit "6(3)".
     */
    static boolean samePlace(Address gold, Address stored) {
        if (gold == null || stored == null) return false;
        if (!gold.number().equals(stored.number())) return false;
        if (gold.chapter() != null && stored.chapter() != null && !gold.chapter().equals(stored.chapter())) return false;
        List<String> a = gold.clauses(), b = stored.clauses();
        int n = Math.min(a.size(), b.size());
        return a.subList(0, n).equals(b.subList(0, n));
    }

    /** Any place the stored citation names is the gold duty's place. */
    static boolean cites(String storedCitation, Address gold) {
        for (Address s : storedAddresses(storedCitation)) if (samePlace(gold, s)) return true;
        return false;
    }
}
