package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The clauses inside one paragraph's stored text, as RBI prints them: numbered "(1)", lettered "(a)", roman "(i)",
 * provisos ("Provided that", "Provided further that") and Explanations ("Explanation 1:"). Each comes back as a
 * {@link ClauseSpan} with offsets into the paragraph text (the same offsets {@link QuoteSpan} uses) and a label such as
 * "(1)(b)", "proviso", "(b) second proviso" or "Explanation 1". Only RBI's own markers are read; no label is made up.
 * Pure.
 *
 * <p>A marker counts when it starts a line or follows ":", ";", ",", ".", a dash, "and" or "or", and it is the first of
 * its series ("(1)", "(a)", "(i)") or the next one after a clause already open ("(c)" after "(b)"). So "(b)" cited
 * inside a sentence ("as per clause (b) above") is never taken for a clause. "(i)" is the letter after "(h)" when that
 * is open and no "(ii)" comes before a "(j)", else the first roman clause. A proviso or Explanation that follows a full
 * stop (or starts a line after one) belongs to the paragraph and closes every clause; one that follows ":" (on the same
 * line or the next) or ";" belongs to the clause it qualifies.
 */
public final class ClauseSpans {
    private ClauseSpans() {}

    public enum Kind { CLAUSE, PROVISO, EXPLANATION }

    /**
     * One clause: characters {@code start} (inclusive) to {@code end} (exclusive) of the paragraph text, trailing spaces
     * left out; {@code depth} 0 for a clause of the paragraph itself, 1 for one inside it, and so on.
     */
    public record ClauseSpan(int start, int end, String label, Kind kind, int depth) {
        public boolean contains(int s, int e) { return start <= s && e <= end; }
        public String in(String body) { return body.substring(start, end); }
        public QuoteSpan span() { return new QuoteSpan(start, end); }
    }

    private enum Series { NUM, LETTER, ROMAN, UPPER, UPPER_ROMAN }

    /** One way of reading a marker: its series, its place in it, and for an inserted "(ba)" or "(1A)" the clause it follows. */
    private record Reading(Series series, int value, boolean inserted) {}

    /** {@code kind} null: a line of the paragraph's own words after a clause that ended with a full stop; it ends every clause. */
    private record Token(int start, Kind kind, String label, List<Reading> readings, boolean ownsLine) {}

    private static final class Node {
        final Kind kind; final Series series; int value; final int start; final String label; final int depth;
        int provisos, explanations;
        /** A lettered "(h)" holding a roman "(i)": the letter after it is then "(j)", since "(i)" was taken by the list. */
        boolean romanInside;
        Node(Kind kind, Series series, int value, int start, String label, int depth) {
            this.kind = kind; this.series = series; this.value = value; this.start = start; this.label = label; this.depth = depth;
        }
    }

    private static final Pattern BRACKET = Pattern.compile("\\((\\d{1,3}[A-Z]?|[a-z]{1,7}|[A-Z]{1,4})\\)(?=[\\s\u00a0]|$)");
    /** "a) ", "ii. ", "3) " at the start of a line: RBI's other way of printing a clause. */
    private static final Pattern LINE_MARKER = Pattern.compile("(?m)^[ \\t]*([a-z]{1,2}|[ivx]{1,6}|\\d{1,2})([.)])[ \\t]+(?=\\S)");
    private static final Pattern PROVISO = Pattern.compile("Provided\\s+(?:(?:further|also|however|always)\\s+)*that\\b");
    private static final Pattern EXPLANATION = Pattern.compile(
            "Explanation(?:\\s*[-\u2013\u2014]?\\s*(\\d{1,2}|[IVX]{1,4}|\\((?:\\d{1,2}|[ivx]{1,4})\\)))?\\s*(?:[:.\u2013\u2014-]|\\s*\\n)");
    /** "clause", "paragraph 4", "sub-clauses (a)," just before a marker: the marker is cited, not printed as a clause. */
    private static final Pattern CITED_BEFORE = Pattern.compile(
            "(?i)\\b(?:sub-)?(?:clauses?|paragraphs?|paras?|items?|sections?|rules?|regulations?|provisos?|chapters?|annex(?:ure)?s?)\\.?"
                    + "\\s*(?:\\d[\\w.\\-]*)?\\s*(?:\\([0-9A-Za-z]{1,7}\\)\\s*(?:,|and|or|to|-|\u2013)?\\s*)*$");
    private static final List<String> ORDINALS = List.of("", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth");

    /** Every clause of the paragraph, in the order they start. */
    public static List<ClauseSpan> of(String body) {
        List<ClauseSpan> out = new ArrayList<>();
        if (body == null || body.isBlank()) return out;
        List<Node> stack = new ArrayList<>();
        int[] rootCounts = new int[2];
        List<Token> tokens = tokens(body);
        for (int ti = 0; ti < tokens.size(); ti++) {
            Token t = tokens.get(ti);
            if (t.kind() == null) { close(body, stack, 0, t.start(), out); continue; }
            switch (t.kind()) {
                case CLAUSE -> clause(body, romanAfterH(t, stack, tokens, ti), stack, out);
                case PROVISO, EXPLANATION -> qualifier(body, t, stack, out, rootCounts);
            }
        }
        close(body, stack, 0, body.length(), out);
        out.sort((a, b) -> a.start() != b.start() ? Integer.compare(a.start(), b.start()) : Integer.compare(a.depth(), b.depth()));
        return out;
    }

    /**
     * "(i)" after an open "(h)" is the letter, unless a "(ii)" comes before any "(j)": then it opens a roman list inside
     * "(h)" ("(h) the following, namely: (i) ...; (ii) ..."). Returns the token with only the reading that fits.
     */
    private static Token romanAfterH(Token t, List<Node> stack, List<Token> tokens, int at) {
        Reading letter = null, roman = null;
        for (Reading r : t.readings()) {
            if (r.inserted() || r.value() != (r.series() == Series.LETTER || r.series() == Series.UPPER ? 9 : 1)) continue;
            if (r.series() == Series.LETTER || r.series() == Series.UPPER) letter = r;
            else roman = r;
        }
        if (letter == null || roman == null) return t;
        final Series letterSeries = letter.series(), romanSeries = roman.series();
        boolean hOpen = stack.stream().anyMatch(n -> n.kind == Kind.CLAUSE && n.series == letterSeries && n.value == 8);
        if (!hOpen) return t;
        for (int i = at + 1; i < tokens.size(); i++) {
            Token n = tokens.get(i);
            if (n.kind() != Kind.CLAUSE) continue;
            for (Reading r : n.readings()) {
                if (r.inserted()) continue;
                if (r.series() == romanSeries && r.value() == 2) return new Token(t.start(), t.kind(), t.label(), List.of(roman), t.ownsLine());
                if (r.series() == letterSeries && r.value() == 10) return new Token(t.start(), t.kind(), t.label(), List.of(letter), t.ownsLine());
            }
        }
        return new Token(t.start(), t.kind(), t.label(), List.of(letter), t.ownsLine());
    }

    private static void clause(String body, Token t, List<Node> stack, List<ClauseSpan> out) {
        for (int i = stack.size() - 1; i >= 0; i--) {
            Node n = stack.get(i);
            if (n.kind != Kind.CLAUSE) continue;
            for (Reading r : t.readings()) {
                if (r.series() != n.series) continue;
                boolean next = !r.inserted() && (r.value() == n.value + 1 || (n.romanInside && r.value() == n.value + 2));
                boolean insertedAfter = r.inserted() && r.value() == n.value;
                if (!next && !insertedAfter) continue;
                close(body, stack, i, t.start(), out);
                stack.add(new Node(Kind.CLAUSE, r.series(), next ? r.value() : n.value, t.start(),
                        join(parentLabel(stack), t.label()), i));
                return;
            }
        }
        for (Reading r : t.readings()) {
            if (r.inserted() || r.value() != 1) continue;
            boolean seriesOpen = stack.stream().anyMatch(n -> n.kind == Kind.CLAUSE && n.series == r.series());
            if (seriesOpen) continue;
            if (!stack.isEmpty() && (r.series() == Series.ROMAN || r.series() == Series.UPPER_ROMAN)) {
                Node top = stack.get(stack.size() - 1);
                if (top.kind == Kind.CLAUSE && (top.series == Series.LETTER || top.series == Series.UPPER) && top.value == 8) top.romanInside = true;
            }
            stack.add(new Node(Kind.CLAUSE, r.series(), 1, t.start(), join(parentLabel(stack), t.label()), stack.size()));
            return;
        }
    }

    private static void qualifier(String body, Token t, List<Node> stack, List<ClauseSpan> out, int[] rootCounts) {
        int owner = -1;
        if (!t.ownsLine()) for (int i = stack.size() - 1; i >= 0; i--) if (stack.get(i).kind == Kind.CLAUSE) { owner = i; break; }
        close(body, stack, owner + 1, t.start(), out);
        int which = t.kind() == Kind.PROVISO ? 0 : 1;
        int count;
        if (owner < 0) count = ++rootCounts[which];
        else {
            Node o = stack.get(owner);
            count = which == 0 ? ++o.provisos : ++o.explanations;
        }
        String piece = t.kind() == Kind.PROVISO ? (count <= 1 ? "proviso" : ordinal(count) + " proviso") : t.label();
        stack.add(new Node(t.kind(), null, count, t.start(), join(parentLabel(stack), piece), stack.size()));
    }

    /** Closes the open clauses from {@code from} to the top at {@code at}, the innermost first. */
    private static void close(String body, List<Node> stack, int from, int at, List<ClauseSpan> out) {
        int end = at;
        while (end > 0 && Character.isWhitespace(body.charAt(end - 1))) end--;
        for (int i = stack.size() - 1; i >= Math.max(from, 0); i--) {
            Node n = stack.remove(i);
            out.add(new ClauseSpan(n.start, Math.max(n.start, end), n.label, n.kind, n.depth));
        }
    }

    private static String parentLabel(List<Node> stack) {
        return stack.isEmpty() ? "" : stack.get(stack.size() - 1).label;
    }

    private static String join(String parent, String piece) {
        if (parent.isEmpty()) return piece;
        if (piece.startsWith("(") && parent.endsWith(")")) return parent + piece;
        return parent + " " + piece;
    }

    private static String ordinal(int n) { return n < ORDINALS.size() ? ORDINALS.get(n - 1) : n + "th"; }

    private static List<Token> tokens(String body) {
        List<Token> out = new ArrayList<>();
        Matcher b = BRACKET.matcher(body);
        while (b.find()) {
            if (!markerBoundary(body, b.start())) continue;
            List<Reading> rs = readings(b.group(1));
            if (!rs.isEmpty()) out.add(new Token(b.start(), Kind.CLAUSE, "(" + b.group(1) + ")", rs, false));
        }
        Matcher l = LINE_MARKER.matcher(body);
        while (l.find()) {
            String m = l.group(1);
            if (m.matches("\\d+") && ".".equals(l.group(2))) continue; // "2. " is a paragraph number, not a clause
            List<Reading> rs = readings(m);
            if (!rs.isEmpty()) out.add(new Token(l.start(1), Kind.CLAUSE, "(" + m + ")", rs, false));
        }
        Matcher p = PROVISO.matcher(body);
        while (p.find()) {
            Boolean line = qualifierBoundary(body, p.start());
            if (line != null) out.add(new Token(p.start(), Kind.PROVISO, "proviso", List.of(), line));
        }
        Matcher e = EXPLANATION.matcher(body);
        while (e.find()) {
            Boolean line = qualifierBoundary(body, e.start());
            if (line == null) continue;
            String no = e.group(1) == null ? null : e.group(1).replaceAll("[()]", "");
            out.add(new Token(e.start(), Kind.EXPLANATION, no == null ? "Explanation" : "Explanation " + no, List.of(), line));
        }
        Set<Integer> taken = new HashSet<>();
        for (Token t : out) taken.add(t.start());
        Matcher tail = TAIL_LINE.matcher(body);
        while (tail.find()) {
            int at = tail.start(1);
            if (taken.contains(at)) continue;
            int i = tail.start() - 1;
            while (i >= 0 && Character.isWhitespace(body.charAt(i))) i--;
            if (i >= 0 && body.charAt(i) == '.') out.add(new Token(at, null, null, List.of(), true));
        }
        out.sort((x, y) -> Integer.compare(x.start(), y.start()));
        return out;
    }

    /** A line that starts with a capitalised word, not a marker: after a full stop, the paragraph's own words again. */
    private static final Pattern TAIL_LINE = Pattern.compile("(?m)^[ \\t]*([A-Z][a-z]+\\b)");

    /** Ways to read a marker's inside: "b", "ii", "3", "1A", "ba", "aa", "C". Empty when it is no clause marker. */
    private static List<Reading> readings(String m) {
        List<Reading> rs = new ArrayList<>();
        if (m.matches("\\d{1,3}")) { rs.add(new Reading(Series.NUM, Integer.parseInt(m), false)); return rs; }
        if (m.matches("\\d{1,3}[A-Z]")) { rs.add(new Reading(Series.NUM, Integer.parseInt(m.substring(0, m.length() - 1)), true)); return rs; }
        boolean lower = m.equals(m.toLowerCase(Locale.ROOT));
        String l = m.toLowerCase(Locale.ROOT);
        int roman = roman(l);
        Series letterSeries = lower ? Series.LETTER : Series.UPPER;
        Series romanSeries = lower ? Series.ROMAN : Series.UPPER_ROMAN;
        if (l.length() == 1) {
            rs.add(new Reading(letterSeries, l.charAt(0) - 'a' + 1, false));
            if (roman > 0) rs.add(new Reading(romanSeries, roman, false));
        } else if (roman > 0) {
            rs.add(new Reading(romanSeries, roman, false));
        } else if (l.length() == 2 && l.charAt(0) == l.charAt(1)) {
            rs.add(new Reading(letterSeries, 26 + l.charAt(0) - 'a' + 1, false));
        } else if (l.length() == 2) {
            rs.add(new Reading(letterSeries, l.charAt(0) - 'a' + 1, true));
        }
        // "(ia)", "(iia)", "(iva)": a clause inserted after a roman one.
        if (l.length() >= 2 && l.length() <= 5 && Character.isLetter(l.charAt(l.length() - 1)) && "ivx".indexOf(l.charAt(l.length() - 1)) < 0) {
            int before = roman(l.substring(0, l.length() - 1));
            if (before > 0) rs.add(new Reading(romanSeries, before, true));
        }
        return rs;
    }

    /** The value of a roman numeral written with i, v and x only ("iv" is 4); 0 when it isn't one. */
    static int roman(String s) {
        if (!s.matches("[ivx]{1,6}")) return 0;
        int total = 0, prev = 0;
        for (int i = s.length() - 1; i >= 0; i--) {
            int v = switch (s.charAt(i)) { case 'i' -> 1; case 'v' -> 5; default -> 10; };
            total += v < prev ? -v : v;
            prev = Math.max(prev, v);
        }
        return toRoman(total).equals(s) ? total : 0;
    }

    private static String toRoman(int n) {
        String[] r = {"x", "ix", "v", "iv", "i"};
        int[] v = {10, 9, 5, 4, 1};
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < v.length; i++) while (n >= v[i]) { b.append(r[i]); n -= v[i]; }
        return b.toString();
    }

    private static boolean markerBoundary(String body, int at) {
        int i = at - 1;
        while (i >= 0 && (body.charAt(i) == ' ' || body.charAt(i) == '\t' || body.charAt(i) == '\u00a0')) i--;
        if (i < 0) return true;
        char c = body.charAt(i);
        boolean punct = c == '\n' || c == ':' || c == ';' || c == ',' || c == '.' || c == '-' || c == '\u2013' || c == '\u2014';
        boolean word = !punct && (endsWithWord(body, i + 1, "and") || endsWithWord(body, i + 1, "or"));
        if (!punct && !word) return false;
        int from = Math.max(0, at - 80);
        return !CITED_BEFORE.matcher(body.substring(from, at)).find();
    }

    private static boolean endsWithWord(String body, int end, String w) {
        int s = end - w.length();
        return s >= 0 && body.regionMatches(true, s, w, 0, w.length()) && (s == 0 || !Character.isLetterOrDigit(body.charAt(s - 1)));
    }

    /**
     * True when a proviso or Explanation at {@code at} belongs to the paragraph (it starts the text or a line, or follows
     * a full stop); false when it follows ":", ";" or a dash and so qualifies the clause before it; null when it is
     * inside a sentence and so is not one.
     */
    private static Boolean qualifierBoundary(String body, int at) {
        int i = at - 1;
        while (i >= 0 && (body.charAt(i) == ' ' || body.charAt(i) == '\t' || body.charAt(i) == '\u00a0')) i--;
        if (i < 0) return true;
        char c = body.charAt(i);
        if (c == '\n') {
            // "(b) do y:\nProvided that ...": a proviso on its own line after a colon qualifies what the colon ends.
            int j = i;
            while (j >= 0 && Character.isWhitespace(body.charAt(j))) j--;
            return j >= 0 && body.charAt(j) == ':' ? Boolean.FALSE : Boolean.TRUE;
        }
        if (c == '.') return true;
        if (c == ':' || c == ';' || c == '-' || c == '\u2013' || c == '\u2014' || c == ',') return false;
        return null;
    }

    // ---- finding a clause by its label ----

    /**
     * A label in one spelling, for comparing: lower case, no spaces between brackets, "first proviso" as "proviso",
     * "Explanation I" as "explanation 1", "proviso to clause (b)" as "(b) proviso". Empty for none.
     */
    public static String normalise(String label) {
        if (label == null) return "";
        String s = label.strip().toLowerCase(Locale.ROOT).replace('\u00a0', ' ').replaceAll("\\s+", " ");
        Matcher to = Pattern.compile("^((?:\\w+ )?proviso) to (?:sub-)?(?:clause|sub-paragraph|item) ?(\\(.+\\))$").matcher(s);
        if (to.matches()) s = to.group(2) + " " + to.group(1);
        s = s.replaceAll("\\b(?:sub-)?(?:clause|sub-paragraph|item|para(?:graph)?)\\s*(?=\\()", "");
        s = s.replaceAll("\\)\\s+\\(", ")(").replaceAll("\\bfirst proviso\\b", "proviso").strip();
        Matcher ex = Pattern.compile("explanation\\s*\\(?([ivx]{1,4}|\\d{1,2})\\)?").matcher(s);
        StringBuilder b = new StringBuilder();
        while (ex.find()) {
            String n = ex.group(1);
            int v = n.matches("\\d+") ? Integer.parseInt(n) : roman(n);
            ex.appendReplacement(b, "explanation " + v);
        }
        ex.appendTail(b);
        return b.toString().strip();
    }

    /**
     * The clause a label names: the one with that label, else the only one whose label ends with it ("(ii)" for
     * "(a)(ii)" when there is no other "(ii)"). Null when none or several fit.
     */
    public static ClauseSpan find(List<ClauseSpan> spans, String label) {
        String want = normalise(label);
        if (want.isEmpty()) return null;
        for (ClauseSpan s : spans) if (normalise(s.label()).equals(want)) return s;
        ClauseSpan only = null;
        for (ClauseSpan s : spans) {
            String have = normalise(s.label());
            boolean tail = have.endsWith(want) && (want.startsWith("(") || have.endsWith(" " + want));
            if (!tail) continue;
            if (only != null) return null;
            only = s;
        }
        return only;
    }

    /** The innermost clause holding all of [start, end), or null when only the whole paragraph does. */
    public static ClauseSpan innermost(List<ClauseSpan> spans, int start, int end) {
        ClauseSpan best = null;
        for (ClauseSpan s : spans) {
            if (!s.contains(start, end)) continue;
            if (best == null || s.depth() > best.depth() || (s.depth() == best.depth() && s.end() - s.start() < best.end() - best.start())) best = s;
        }
        return best;
    }

    /** What an address adds after the paragraph number: "(1)(b)" as it is, " proviso" with a space; "" for none. */
    public static String suffix(String label) {
        if (label == null || label.isBlank()) return "";
        return label.startsWith("(") ? label : " " + label;
    }

    /**
     * A part as an amendment names it, as a label: "clause (b)" is "(b)", "sub-clause (ii) of clause (a)" is "(a)(ii)",
     * "sub-paragraph (3)" is "(3)", "second proviso" and "Explanation 1" stay. Null for the whole paragraph.
     */
    public static String fromPart(String part) {
        if (part == null || part.isBlank()) return null;
        String p = part.strip();
        String lower = p.toLowerCase(Locale.ROOT);
        if (lower.endsWith("proviso") || lower.startsWith("explanation")) return p;
        List<String> labels = new ArrayList<>();
        Matcher m = Pattern.compile("\\(([0-9A-Za-z]{1,7})\\)").matcher(p);
        while (m.find()) labels.add("(" + m.group(1) + ")");
        if (labels.isEmpty()) return null;
        // "sub-clause (ii) of clause (a)": the outer one is named last.
        if (lower.contains(" of ")) java.util.Collections.reverse(labels);
        return String.join("", labels);
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(51)
    public static final class Description extends PartDescription {
        public Description() {
            super("clause-spans", "Clauses inside a paragraph",
                    "Placing a duty's quote (Simplify with AI, the re-anchor job, the review screen), applying amendments to a clause, and the hand-check score's clause measure.",
                    List.of(
                            "A paragraph's clauses are read from RBI's own markers: \"(1)\", \"(a)\", \"(i)\", \"a)\" or \"ii.\" at the start of a line, provisos (\"Provided that\", \"Provided further that\") and Explanations (\"Explanation 1:\").",
                            "A marker counts only when it starts a line or follows a colon, semicolon, comma, full stop, dash, \"and\" or \"or\", and is the first of its series or the next one after a clause already open. A marker that follows \"clause\", \"paragraph\" or the like is a citation, not a clause.",
                            "\"(i)\" is the letter after \"(h)\" when \"(h)\" is open, unless a \"(ii)\" comes before any \"(j)\": then it starts a roman list inside \"(h)\". Otherwise \"(i)\" is the first roman clause; \"(v)\" and \"(x)\" are read the same way. Inserted clauses such as \"(ba)\", \"(ia)\" and \"(1A)\" follow the clause they were put after.",
                            "A clause runs to the next clause of its own series or of a series above it, or to the end of the clause it sits in. A line of ordinary words starting with a capital after a clause that ended with a full stop is the paragraph's own text again, so it ends every clause.",
                            "A proviso or Explanation that follows a full stop, or starts a line after one, belongs to the paragraph and ends every clause; one that follows a colon (on the same line or the next) or a semicolon belongs to the clause before it. The second is \"second proviso\".",
                            "Addresses add the clause: \"Ch IV, 2(1)(b)\", \"Para 5.1 proviso\", \"Para 7 Explanation 1\". A duty's clause is the one its citation names when that clause is in the paragraph, else the innermost clause that holds its whole quoted sentence, else none.",
                            "The clause's place is kept as offsets into the paragraph's text, like the quote's, so it can be shown and checked against the same text."),
                    List.of(
                            "A proviso written on the same line after a list of clauses may qualify the whole paragraph; it is read as the last clause's when it follows a colon or semicolon.",
                            "A clause series that restarts after a paragraph-level proviso is not read again.",
                            "Notes and footnotes are not clauses."));
        }
    }
}
