package com.eqomply.rbisimplify.amendment;

import com.eqomply.rbisimplify.amendment.AmendmentOperation.Kind;
import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads RBI's amendment wording into operations on the parent's text: words substituted, inserted or deleted, a
 * paragraph or part of one (clause, sub-paragraph, proviso, Explanation) substituted, inserted or deleted. Quoted text
 * is RBI's new or old words and is never read as an instruction. A sentence that reads like an instruction but that the
 * grammar can't read becomes an UNREAD operation, which always fails, so nothing is skipped quietly. Pure.
 */
public final class AmendmentGrammar {
    private AmendmentGrammar() {}

    // ---------- quotes ----------

    /** A quoted span: {@code start} at its opening mark, {@code end} after its closing mark, {@code inner} the words. */
    record Quote(int start, int end, String inner) {}

    /** The top-level quoted spans of {@code text}: “…”, "…", ‘…’ and '…' (an apostrophe inside a word is not a quote). */
    static List<Quote> quotes(String text) {
        List<Quote> out = new ArrayList<>();
        int i = 0, n = text.length();
        while (i < n) {
            char c = text.charAt(i);
            int close = -1;
            if (c == '\u201c') close = matchCurly(text, i);
            else if (c == '"') close = text.indexOf('"', i + 1);
            else if (c == '\u2018' || (c == '\'' && (i == 0 || !Character.isLetterOrDigit(text.charAt(i - 1))))) close = closingSingle(text, i, c);
            if (close > i) {
                out.add(new Quote(i, close + 1, text.substring(i + 1, close)));
                i = close + 1;
            } else i++;
        }
        return out;
    }

    private static int matchCurly(String text, int open) {
        int depth = 0;
        for (int i = open; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u201c') depth++;
            else if (c == '\u201d' && --depth == 0) return i;
        }
        return -1;
    }

    /** The closing single mark: one not followed by a letter (so "NBFC’s" is not the end), and not straight after a space. */
    private static int closingSingle(String text, int open, char kind) {
        char want = kind == '\u2018' ? '\u2019' : '\'';
        for (int i = open + 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u201c') { int m = matchCurly(text, i); if (m > 0) { i = m; continue; } }
            if (c != want) continue;
            boolean letterAfter = i + 1 < text.length() && Character.isLetter(text.charAt(i + 1));
            if (!letterAfter && !Character.isWhitespace(text.charAt(i - 1))) return i;
        }
        return -1;
    }

    /** The text with every quoted span blanked out: what the amendment itself says, not the words it puts in. */
    public static String withoutQuotes(String text) {
        if (text == null) return "";
        StringBuilder b = new StringBuilder(text);
        for (Quote q : quotes(text)) for (int i = q.start(); i < q.end(); i++) b.setCharAt(i, ' ');
        return b.toString();
    }

    // ---------- units ----------

    private static final char OPEN = '\u0001', CLOSE = '\u0002';
    private static final String QT = OPEN + "(\\d+)" + CLOSE;
    private static final Pattern TOKEN = Pattern.compile(QT);

    /** A list item that starts an instruction: "(i) in paragraph", "(b) sub-paragraph (iii) shall". */
    private static final Pattern LIST_ITEM = Pattern.compile(
            "(?<=^|[\\s:;\u2014\u2013-])\\((?:[ivx]{1,5}|[a-z]{1,2}|\\d{1,2})\\)\\s+(?=(?:in|for|after|before|below|above|at|the|a|sub|clause|item|para|paragraph|paragraphs|existing|proviso|explanation|words?)\\b)",
            Pattern.CASE_INSENSITIVE);
    /** Words a full stop can follow without ending the sentence. */
    private static final Pattern NO_END_BEFORE = Pattern.compile("(?i)(?:\\bpara|\\bparas|\\bparagraph|\\bno|\\bnos|\\brs|\\bviz|\\bcl|\\bi\\.e|\\be\\.g|\\bsr|\\bvol|\\bdt)$");
    private static final Pattern LEADING_NUMBER = Pattern.compile("^\\s*(?:\\d{1,3}[A-Z]?\\.(?!\\d)|\\((?:[ivx]{1,5}|[a-z]{1,2}|\\d{1,2})\\))\\s*",
            Pattern.CASE_INSENSITIVE);

    /** The text cut into instruction units, quotes kept as tokens; a unit of quotes only belongs to the one before it. */
    static List<String> units(String masked) {
        List<String> raw = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        int n = masked.length();
        for (int i = 0; i < n; i++) {
            char c = masked.charAt(i);
            if (c == '\n') { flush(raw, cur); continue; }
            if (c == ';') { cur.append(c); flush(raw, cur); continue; }
            if (c == '.' && (i + 1 == n || Character.isWhitespace(masked.charAt(i + 1)))) {
                String before = cur.toString().strip();
                int j = i + 1;
                while (j < n && masked.charAt(j) == ' ') j++;
                boolean nextStarts = j >= n || masked.charAt(j) == '\n' || Character.isUpperCase(masked.charAt(j)) || masked.charAt(j) == '('
                        || Character.isDigit(masked.charAt(j)) || masked.charAt(j) == OPEN;
                // "7. Every NBFC ...": the full stop after a paragraph's own number doesn't end a sentence.
                boolean ownNumber = before.matches("\\d{1,3}[A-Za-z]{0,3}(?:\\.\\d{1,3}[A-Za-z]?)*");
                if (nextStarts && !ownNumber && !NO_END_BEFORE.matcher(before).find()) { cur.append(c); flush(raw, cur); continue; }
            }
            cur.append(c);
        }
        flush(raw, cur);
        List<String> split = new ArrayList<>();
        for (String u : raw) {
            Matcher m = LIST_ITEM.matcher(u);
            int last = 0;
            while (m.find()) {
                if (m.start() > last) split.add(u.substring(last, m.start()));
                last = m.start();
            }
            split.add(u.substring(last));
        }
        List<String> out = new ArrayList<>();
        for (String u : split) {
            String t = u.strip();
            if (t.isEmpty()) continue;
            if (!out.isEmpty() && quotesOnly(t)) { out.set(out.size() - 1, out.get(out.size() - 1) + " " + t); continue; }
            out.add(t);
        }
        return out;
    }

    private static void flush(List<String> out, StringBuilder cur) {
        if (!cur.toString().isBlank()) out.add(cur.toString());
        cur.setLength(0);
    }

    private static boolean quotesOnly(String unit) {
        return unit.charAt(0) == OPEN || TOKEN.matcher(unit).replaceAll("").replaceAll("[\\s.,;:\u2014\u2013-]", "").isEmpty();
    }

    // ---------- patterns ----------

    private static final int CI = Pattern.CASE_INSENSITIVE;
    static final String NUM = "\\d{1,3}[A-Za-z]{0,3}(?:\\.\\d{1,3}[A-Za-z]{0,2})*(?:\\s?\\([0-9A-Za-z]{1,5}\\))*";
    /** "paragraph 5.2", "para 3(b)", "paragraph 2 of Chapter IV". */
    private static final Pattern REF = Pattern.compile("\\bpara(?:graph)?s?\\.?\\s*(" + NUM + ")(?:\\s+of\\s+chapter\\s+([IVXLC]+[A-Z]?|\\d{1,2}))?"
            + "(?:\\s+of\\s+(?:the\\s+)?(annex(?:ure)?|appendix)\\s*[-\u2013\u2014]?\\s*([IVXLC]+|\\d{1,2}|[A-Z])\\b)?", CI);
    /** "paragraph 3 of Part B", "of Schedule II": a place inside the parent the grammar can't name, so it isn't guessed. */
    private static final Pattern UNNAMED_PLACE = Pattern.compile("^\\s*,?\\s+of\\s+(?:the\\s+)?(?:part|section|schedule|form|table|sub-section)\\b", CI);
    /** "wherever they occur in the Directions": a change across the whole parent, which no one paragraph stands for. */
    private static final Pattern WHOLE_PARENT = Pattern.compile(
            "\\b(?:wherever\\s+(?:they|it)\\s+(?:occurs?|appears?)|throughout)\\b.{0,40}?\\b(?:these|this|the|said)\\s+(?:said\\s+)?(?:master\\s+)?(?:directions?|circulars?|notifications?|guidelines)\\b"
                    + "|\\bthroughout\\s+the\\s+(?:master\\s+)?(?:directions?|circular|notification)\\b", CI);
    /** The paragraph named by "paragraph 3 of Part B" and the like, which the grammar doesn't place: its operations are unread. */
    private static final String UNNAMED = "\u0000unnamed";
    /** "3. In paragraph ...": a new numbered item of the amendment, which starts afresh (no paragraph carried over). */
    private static final Pattern NEW_ITEM = Pattern.compile("^\\s*\\d{1,3}[A-Z]?\\.(?!\\d)\\s");
    /** "paragraphs 9 and 10", "paragraphs 9, 10 and 12", "paragraphs 9 to 11". */
    private static final Pattern REF_LIST = Pattern.compile("\\bpara(?:graph)?s\\.?\\s*(" + NUM + "(?:\\s*(?:,|and|to|&)\\s*" + NUM + ")+)", CI);
    private static final String PART_NOUN = "(?:sub-clause|clause|sub-paragraph|sub-para|item|sub-item)";
    private static final Pattern PART = Pattern.compile("\\b(" + PART_NOUN + ")\\s*(\\([0-9A-Za-z]{1,5}\\))(?:\\s+(?:of|to)\\s+(" + PART_NOUN
            + ")\\s*(\\([0-9A-Za-z]{1,5}\\)))?", CI);
    private static final Pattern PROVISO = Pattern.compile("\\b(?:(first|second|third|fourth|fifth)\\s+)?proviso\\b", CI);
    private static final Pattern EXPLANATION = Pattern.compile("\\bexplanation(?:\\s+(\\d{1,2}|[IVX]{1,4})\\b)?", CI);

    private static final String BE = "(?:shall\\s+be|shall\\s+stand|stands?|is\\s+hereby|are\\s+hereby|is|are|be|may\\s+be)\\s+";
    private static final Pattern SUBST = Pattern.compile(BE + "(?:substituted|replaced)\\b", CI);
    private static final Pattern INSERT = Pattern.compile(BE + "(?:inserted|added|included|appended)\\b", CI);
    private static final Pattern DELETE = Pattern.compile(BE + "(?:deleted|omitted|removed|withdrawn|dropped)\\b", CI);
    private static final Pattern READ_AS = Pattern.compile("\\bshall\\s+(?:be\\s+)?read\\s+as\\b", CI);
    /** Wording that changes the text in a way the grammar doesn't read: it is recorded as unread. */
    private static final Pattern OTHER_CHANGE = Pattern.compile("\\b(?:shall\\s+be\\s+(?:renumbered|re-numbered|amended|modified|revised)|stand\\s+amended)\\b", CI);
    private static final String WORDS = "(?:words?|figures?|expressions?|letters?|terms?|phrases?|amounts?|numbers?|dates?|signs?|brackets?|figures?\\s+and\\s+words?|words?\\s+and\\s+figures?|words?,?\\s+figures?\\s+and\\s+letters?)";
    private static final String GAP = "[^" + OPEN + "]{0,60}?";

    private static final Pattern SUB_FOR = Pattern.compile("\\bfor\\s+the\\s+" + WORDS + "\\s+" + QT + GAP + "[\\s,]*(?:the\\s+" + WORDS + "\\s+)?" + QT + GAP + SUBST.pattern(), CI);
    private static final Pattern SUB_BY = Pattern.compile("\\bthe\\s+" + WORDS + "\\s+" + QT + GAP + SUBST.pattern() + "\\s+(?:by|with)\\s+(?:the\\s+" + WORDS + "\\s+)?" + QT, CI);
    private static final Pattern SUB_IMPERATIVE = Pattern.compile("\\b(?:substitute|replace)\\s+(?:the\\s+" + WORDS + "\\s+)?" + QT + "\\s+(?:with|by)\\s+(?:the\\s+" + WORDS + "\\s+)?" + QT, CI);
    private static final Pattern INS_AFTER_WORDS = Pattern.compile("\\b(after|before)\\s+the\\s+" + WORDS + "\\s+" + QT + GAP + "[\\s,]*(?:the\\s+" + WORDS + "\\s+)?" + QT + GAP + INSERT.pattern(), CI);
    private static final Pattern INS_WORDS_AFTER = Pattern.compile("\\bthe\\s+" + WORDS + "\\s+" + QT + "\\s+" + INSERT.pattern() + "\\s+(after|before)\\s+the\\s+" + WORDS + "\\s+" + QT, CI);
    private static final Pattern INS_WORDS_END = Pattern.compile("\\bat\\s+the\\s+end" + GAP + "[\\s,]*the\\s+" + WORDS + "\\s+" + QT + GAP + INSERT.pattern(), CI);
    private static final Pattern INS_WORDS_END_AFTER = Pattern.compile("\\bthe\\s+" + WORDS + "\\s+" + QT + "\\s+" + INSERT.pattern() + "\\s+at\\s+the\\s+end\\b", CI);
    private static final Pattern DEL_WORDS = Pattern.compile("\\bthe\\s+" + WORDS + "\\s+" + QT + GAP + DELETE.pattern(), CI);
    private static final Pattern DEL_WORDS_IMPERATIVE = Pattern.compile("\\b(?:delete|omit)\\s+the\\s+" + WORDS + "\\s+" + QT, CI);
    private static final Pattern FOLLOWING = Pattern.compile("\\b(?:the\\s+following|as\\s+(?:under|follows)|namely)\\b", CI);
    /** What a "the following ..." or "a new ..." insert puts in: a paragraph, or a part. */
    private static final Pattern INSERTED_NOUN = Pattern.compile("\\b(?:the\\s+following|a\\s+new|new)\\s+(?:new\\s+)?(paragraphs?|paras?|sub-paragraphs?|sub-paras?|sub-clauses?|clauses?|items?|provisos?|explanations?)?\\s*(" + NUM + "|\\([0-9A-Za-z]{1,5}\\))?", CI);
    private static final Pattern AS_PARAGRAPH = Pattern.compile("\\bas\\s+(?:a\\s+new\\s+)?para(?:graph)?\\.?\\s*(" + NUM + ")", CI);
    private static final Pattern AFTER_ANCHOR = Pattern.compile("\\b(?:after|below)\\s+(?:the\\s+)?(?:existing\\s+)?(.{0,80}?)(?=,|\\s+the\\s+following|\\s+a\\s+new|\\s+shall|\\s+" + BE + "|\\s+as\\s|$)", CI);
    private static final Pattern AT_END = Pattern.compile("\\bat\\s+the\\s+end\\b", CI);
    private static final Pattern LEADING_PARA_NO = Pattern.compile("^\\s*(?:para(?:graph)?\\.?\\s*)?(\\d{1,3}[A-Za-z]{0,3}(?:\\.\\d{1,3}[A-Za-z]{0,2})*)\\s*[.)]\\s+");

    // ---------- parsing ----------

    /** Every operation the amendment's text gives, in its order. */
    public static List<AmendmentOperation> parse(String text) {
        if (text == null || text.isBlank()) return List.of();
        List<Quote> quotes = quotes(text);
        StringBuilder masked = new StringBuilder();
        int at = 0;
        for (int i = 0; i < quotes.size(); i++) {
            Quote q = quotes.get(i);
            masked.append(text, at, q.start()).append(OPEN).append(i).append(CLOSE);
            at = q.end();
        }
        masked.append(text.substring(at));
        List<String> units = units(masked.toString().replace('\u00a0', ' ').replace("\r", ""));
        List<AmendmentOperation> out = new ArrayList<>();
        String context = null;
        for (int u = 0; u < units.size(); u++) {
            if (NEW_ITEM.matcher(units.get(u)).find()) context = null;
            String unit = squash(LEADING_NUMBER.matcher(units.get(u)).replaceFirst(""));
            String sentence = restore(unit, quotes);
            Matcher ref = REF.matcher(unit);
            String own = ref.find() ? target(ref) : null;
            if (own != null && UNNAMED_PLACE.matcher(unit.substring(ref.end())).find()) own = UNNAMED;
            boolean changes = SUBST.matcher(unit).find() || INSERT.matcher(unit).find() || DELETE.matcher(unit).find()
                    || READ_AS.matcher(unit).find();
            if (!changes) {
                if (OTHER_CHANGE.matcher(unit).find()) out.add(AmendmentOperation.unread(sentence));
                else if (own != null) context = own;
                continue;
            }
            List<String> following = new ArrayList<>();
            if (FOLLOWING.matcher(unit).find() && !TOKEN.matcher(unit.substring(lastIndexOfFollowing(unit))).find()) {
                // The new text follows without quotes: the next units, up to the next instruction.
                while (u + 1 < units.size() && !instruction(units.get(u + 1))) following.add(restore(squash(units.get(++u)), quotes));
            }
            // "wherever they occur in the Directions" changes every paragraph: no paragraph named before stands for it.
            String target = own != null ? own : WHOLE_PARENT.matcher(unit).find() ? null : context;
            if (UNNAMED.equals(target)) {
                // "In paragraph 3 of Part B, ...": not a paragraph the parent's numbers name, so nothing is guessed.
                out.add(AmendmentOperation.unread(sentence));
                if (own != null) context = own;
                continue;
            }
            List<AmendmentOperation> ops = read(unit, sentence, quotes, target, following);
            if (ops.isEmpty()) out.add(AmendmentOperation.unread(sentence));
            out.addAll(ops);
            if (own != null) context = own;
        }
        return out;
    }

    private static int lastIndexOfFollowing(String unit) {
        Matcher m = FOLLOWING.matcher(unit);
        int at = 0;
        while (m.find()) at = m.start();
        return at;
    }

    /** A unit that gives its own instruction (so it isn't new text of the one before). */
    private static boolean instruction(String unit) {
        String u = squash(LEADING_NUMBER.matcher(unit).replaceFirst(""));
        boolean verb = SUBST.matcher(u).find() || INSERT.matcher(u).find() || DELETE.matcher(u).find() || READ_AS.matcher(u).find();
        return verb && (REF.matcher(u).find() || PART.matcher(u).find() || PROVISO.matcher(u).find() || u.toLowerCase(Locale.ROOT).startsWith("in "));
    }

    private static List<AmendmentOperation> read(String unit, String sentence, List<Quote> quotes, String context, List<String> following) {
        String head = head(unit);
        // Words first: their quotes say exactly which words.
        Matcher m;
        if ((m = SUB_FOR.matcher(unit)).find() || (m = SUB_BY.matcher(unit)).find() || (m = SUB_IMPERATIVE.matcher(unit)).find()) {
            return one(Kind.SUBSTITUTE_WORDS, context, part(head), q(quotes, m.group(1)), q(quotes, m.group(2)), false, null, null, sentence);
        }
        if ((m = INS_AFTER_WORDS.matcher(unit)).find()) {
            return one(Kind.INSERT_WORDS, context, part(head), q(quotes, m.group(2)), q(quotes, m.group(3)),
                    "before".equalsIgnoreCase(m.group(1)), null, null, sentence);
        }
        if ((m = INS_WORDS_AFTER.matcher(unit)).find()) {
            return one(Kind.INSERT_WORDS, context, part(head), q(quotes, m.group(3)), q(quotes, m.group(1)),
                    "before".equalsIgnoreCase(m.group(2)), null, null, sentence);
        }
        if ((m = INS_WORDS_END.matcher(unit)).find() || (m = INS_WORDS_END_AFTER.matcher(unit)).find()) {
            return one(Kind.INSERT_WORDS, context, part(head), null, q(quotes, m.group(1)), false, null, null, sentence);
        }
        if ((m = DEL_WORDS.matcher(unit)).find() || (m = DEL_WORDS_IMPERATIVE.matcher(unit)).find()) {
            return one(Kind.DELETE_WORDS, context, part(head), q(quotes, m.group(1)), null, false, null, null, sentence);
        }
        List<String> texts = newTexts(unit, quotes, following);
        if (INSERT.matcher(unit).find()) return insert(unit, head, texts, context, sentence);
        if (SUBST.matcher(unit).find() || READ_AS.matcher(unit).find()) {
            if (texts.isEmpty()) return List.of();
            String part = part(head);
            List<AmendmentOperation> out = new ArrayList<>();
            out.add(new AmendmentOperation(Kind.SUBSTITUTE_PART, context, part, null, null, false, null, texts.get(0), sentence));
            // "substituted by the following: “7. …” “7A. …”": the rest are new paragraphs after it.
            String after = context;
            for (int i = 1; i < texts.size() && part == null; i++) {
                String no = leadingNo(texts.get(i));
                if (no == null) { out.set(0, withText(out.get(0), out.get(0).newText() + "\n" + texts.get(i))); continue; }
                out.add(new AmendmentOperation(Kind.INSERT_PARAGRAPH, after, null, null, null, false, no, texts.get(i), sentence));
                after = no;
            }
            return out;
        }
        if (DELETE.matcher(unit).find()) {
            String part = part(head);
            Matcher list = REF_LIST.matcher(head);
            if (part == null && list.find()) {
                List<AmendmentOperation> out = new ArrayList<>();
                for (String t : expand(list.group(1)))
                    out.add(new AmendmentOperation(Kind.DELETE_PART, t, null, null, null, false, null, null, sentence));
                return out;
            }
            return one(Kind.DELETE_PART, context, part, null, null, false, null, null, sentence);
        }
        return List.of();
    }

    /** An insert: of a paragraph after another, or of a part inside one (after a part, or at the end). */
    private static List<AmendmentOperation> insert(String unit, String head, List<String> texts, String context, String sentence) {
        if (texts.isEmpty()) return List.of();
        Matcher noun = INSERTED_NOUN.matcher(unit);
        String what = null, newNo = null;
        if (noun.find()) {
            what = noun.group(1) == null ? null : noun.group(1).toLowerCase(Locale.ROOT);
            newNo = noun.group(2) != null && noun.group(2).matches("\\d.*") ? noun.group(2).replace(" ", "") : null;
        }
        Matcher as = AS_PARAGRAPH.matcher(unit);
        if (as.find()) { what = "paragraph"; newNo = as.group(1).replace(" ", ""); }
        String anchorTarget = context, anchorPart = null;
        boolean atEnd = AT_END.matcher(unit).find();
        Matcher after = AFTER_ANCHOR.matcher(TOKEN.matcher(unit).replaceAll(" "));
        boolean anchored = false;
        while (!atEnd && !anchored && after.find()) {
            String phrase = after.group(1);
            Matcher r = REF.matcher(phrase);
            String p = part(phrase);
            if (r.find()) { anchorTarget = target(r); anchored = true; }
            if (p != null) { anchorPart = p; anchored = true; }
        }
        if (atEnd) {
            Matcher r = REF.matcher(unit);
            if (r.find()) anchorTarget = target(r);
        }
        boolean paragraph = what != null ? what.startsWith("para") && !what.startsWith("sub") : leadingNo(texts.get(0)) != null && anchorPart == null && !atEnd;
        if (paragraph) {
            List<AmendmentOperation> out = new ArrayList<>();
            String prev = anchorTarget;
            for (int i = 0; i < texts.size(); i++) {
                String no = i == 0 && newNo != null ? newNo : leadingNo(texts.get(i));
                out.add(new AmendmentOperation(Kind.INSERT_PARAGRAPH, prev, null, null, null, false, no, texts.get(i), sentence));
                if (no != null) prev = no;
            }
            return out;
        }
        return List.of(new AmendmentOperation(Kind.INSERT_PART, anchorTarget, atEnd ? null : anchorPart, null, null, false, null,
                String.join("\n", texts), sentence));
    }

    /** The new text: the quotes after "the following" (or "namely", "read as"), else the lines that follow unquoted. */
    private static List<String> newTexts(String unit, List<Quote> quotes, List<String> following) {
        Matcher f = FOLLOWING.matcher(unit);
        Matcher r = READ_AS.matcher(unit);
        int from = f.find() ? f.start() : r.find() ? r.start() : -1;
        List<String> out = new ArrayList<>();
        if (from >= 0) {
            Matcher t = TOKEN.matcher(unit);
            while (t.find()) if (t.start() > from) out.add(quotes.get(Integer.parseInt(t.group(1))).inner().strip());
        }
        if (out.isEmpty() && !following.isEmpty()) out.add(String.join("\n", following).strip());
        out.removeIf(String::isBlank);
        return out;
    }

    /** The part of the unit that names what is changed: before "the following" and before the verb. */
    private static String head(String unit) {
        int cut = unit.length();
        for (Pattern p : List.of(FOLLOWING, SUBST, INSERT, DELETE, READ_AS)) {
            Matcher m = p.matcher(unit);
            if (m.find()) cut = Math.min(cut, m.start());
        }
        // A quote in the head is old or new words, not a part name.
        return TOKEN.matcher(unit.substring(0, cut)).replaceAll(" ");
    }

    /** "clause (b)", "sub-clause (ii) of clause (a)", "second proviso", "Explanation 1", or null. */
    static String part(String text) {
        if (text == null) return null;
        Matcher p = PART.matcher(text);
        if (p.find()) {
            String first = p.group(1).toLowerCase(Locale.ROOT).replace("sub-para", "sub-paragraph").replace("sub-paragraphgraph", "sub-paragraph")
                    + " " + p.group(2);
            return p.group(3) == null ? first : first + " of " + p.group(3).toLowerCase(Locale.ROOT).replace("sub-para", "sub-paragraph")
                    .replace("sub-paragraphgraph", "sub-paragraph") + " " + p.group(4);
        }
        Matcher pr = PROVISO.matcher(text);
        if (pr.find()) return pr.group(1) == null ? "proviso" : pr.group(1).toLowerCase(Locale.ROOT) + " proviso";
        Matcher ex = EXPLANATION.matcher(text);
        if (ex.find()) return ex.group(1) == null ? "Explanation" : "Explanation " + ex.group(1);
        return null;
    }

    private static String target(Matcher ref) {
        String no = ref.group(1).replace(" ", "");
        if (ref.group(3) != null) {
            // "paragraph 2 of Annex I": the annex's own paragraph, never the main text's paragraph 2.
            String word = ref.group(3).toLowerCase(Locale.ROOT).startsWith("appendix") ? "Appendix" : "Annex";
            return word + " " + ref.group(4).toUpperCase(Locale.ROOT) + "/" + no;
        }
        return ref.group(2) == null ? no : "Ch " + ref.group(2).toUpperCase(Locale.ROOT) + " " + no;
    }

    /** "9 and 10" or "9, 10 and 12" each; "9 to 11" each whole number between. */
    static List<String> expand(String list) {
        List<String> out = new ArrayList<>();
        for (String item : list.split("\\s*(?:,|\\band\\b|&)\\s*")) {
            String[] ends = item.split("\\s*\\bto\\b\\s*");
            if (ends.length == 2 && ends[0].strip().matches("\\d+") && ends[1].strip().matches("\\d+")) {
                int a = Integer.parseInt(ends[0].strip()), b = Integer.parseInt(ends[1].strip());
                for (int i = a; i <= b && i - a < 50; i++) out.add(Integer.toString(i));
            } else for (String e : ends) if (!e.isBlank()) out.add(e.strip().replace(" ", ""));
        }
        return out;
    }

    /** The paragraph number a new text starts with ("8A. Every NBFC …" gives "8A"), or null. */
    static String leadingNo(String newText) {
        Matcher m = LEADING_PARA_NO.matcher(newText);
        return m.find() ? m.group(1) : null;
    }

    private static List<AmendmentOperation> one(Kind kind, String target, String part, String oldWords, String newWords, boolean before,
                                                String newNo, String newText, String sentence) {
        return List.of(new AmendmentOperation(kind, target, part, oldWords, newWords, before, newNo, newText, sentence));
    }

    private static AmendmentOperation withText(AmendmentOperation o, String text) {
        return new AmendmentOperation(o.kind(), o.target(), o.part(), o.oldWords(), o.newWords(), o.before(), o.newNo(), text, o.sentence());
    }

    private static String q(List<Quote> quotes, String index) {
        return quotes.get(Integer.parseInt(index)).inner();
    }

    private static String restore(String unit, List<Quote> quotes) {
        Matcher m = TOKEN.matcher(unit);
        StringBuilder b = new StringBuilder();
        while (m.find()) {
            Quote q = quotes.get(Integer.parseInt(m.group(1)));
            m.appendReplacement(b, Matcher.quoteReplacement("\u201c" + q.inner() + "\u201d"));
        }
        m.appendTail(b);
        String s = b.toString().strip();
        return s.length() <= 1000 ? s : s.substring(0, 999) + "…";
    }

    private static String squash(String s) {
        return s.replaceAll("[ \\t]+", " ").strip();
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(46)
    public static final class Description extends PartDescription {
        public Description() {
            super("amendment-grammar", "Reading what an amendment changes",
                    "Apply amendments (apply-amendments), for each amendment whose parent document's text is stored.",
                    List.of(
                            "Words in quote marks are RBI's old or new words, never instructions.",
                            "The text is cut into instructions at full stops, semicolons, line breaks and list items such as (i) or (a).",
                            "Words: \"for the words 'A', the words 'B' shall be substituted\", \"the words 'A' shall be replaced by 'B'\", \"after the words 'A', the words 'B' shall be inserted\", \"the words 'A' shall be deleted\" or omitted.",
                            "Paragraphs and parts: \"paragraph X shall be substituted by the following\", \"after paragraph X, the following paragraph XA shall be inserted\", \"paragraph X shall be deleted\" or omitted, and the same for clauses, sub-clauses, sub-paragraphs, provisos and Explanations.",
                            "An instruction that names no paragraph acts on the paragraph the sentence before it named (\"In paragraph 5, - (a) ...; (b) ...\"), but never across a new numbered item of the amendment, and never when it changes words \"wherever they occur in the Directions\" (that fails, since no one paragraph stands for it).",
                            "\"Paragraph 2 of Annex I\" is the annex's paragraph 2, never the main text's. A paragraph of a Part, Section, Schedule, Form or Table is not guessed: the instruction is recorded as unread.",
                            "New text is the quoted text after \"the following\" or \"namely\"; with no quotes, the lines after it up to the next instruction.",
                            "A sentence that says text is substituted, inserted, deleted, renumbered or amended in a way these rules don't read is kept as an instruction that couldn't be read, and it fails."),
                    List.of(
                            "Renumbering and \"wherever they occur in the Directions\" across many paragraphs are not read: they fail and an editor applies them.",
                            "A paragraph cited as \"sub-paragraph 3\" without brackets is read as paragraph 3.",
                            "An instruction is read by its words only; one RBI words in an unusual way fails rather than being guessed."));
        }
    }
}
