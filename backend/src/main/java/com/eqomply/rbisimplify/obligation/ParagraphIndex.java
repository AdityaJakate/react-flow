package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The stored text of one document's paragraphs, found by the citations obligations use: "12", "12, 14", "41(1)",
 * "5.1", "IV/2", "Ch IV, 2", "Ch IIIA" (a whole chapter) or "Intro" (the preamble). A paragraph whose stored text
 * begins "In short" is an editor's summary, not RBI's words, so it is never a source for a quote. Built the same way
 * by the AI path and the backfill.
 *
 * <p>Some documents number paragraphs again in each chapter, so "2" can be paragraph 2 of Chapter I and of Chapter
 * IV. {@link #resolve} says so (AMBIGUOUS) instead of picking one, and {@link #label} writes such a paragraph with its
 * chapter ("IV/2") so a citation of it names exactly one paragraph.
 */
public final class ParagraphIndex {
    /** One stored paragraph. */
    public record Para(String no, String chapterCode, String chapterName, String body) {
        /**
         * The chapter as an address writes it: "IV" for "Chapter IV: Scope", "Annex II" for "Annex II: Format of the
         * return", else the chapter's own code.
         */
        public String chapterLabel() {
            if (chapterName != null) {
                Matcher m = CHAPTER_NAME.matcher(chapterName.strip());
                if (m.find()) return m.group(1).toUpperCase(Locale.ROOT);
                String annex = annexLabel(chapterName);
                if (annex != null) return annex;
            }
            return chapterCode;
        }

        /** An annex's paragraph ("Annex II", "Appendix A"): always cited with its annex, as RBI's texts cite it. */
        public boolean inAnnex() { return chapterName != null && annexLabel(chapterName) != null; }
    }

    private static final Pattern ANNEX_NAME = Pattern.compile("^(annex(?:ure)?|appendix)\\s*[-\u2013\u2014]?\\s*([ivxlc]+|\\d{1,2}|[a-z])\\b",
            Pattern.CASE_INSENSITIVE);

    /** "Annex II" for a chapter named "Annex II: Format" or "Annexure - 2"; null for any other name. */
    public static String annexLabel(String chapterName) {
        if (chapterName == null) return null;
        Matcher m = ANNEX_NAME.matcher(chapterName.strip());
        if (!m.find()) return null;
        String word = m.group(1).toLowerCase(Locale.ROOT);
        String w = word.startsWith("appendix") ? "Appendix" : word.equals("annexure") ? "Annexure" : "Annex";
        return w + " " + m.group(2).toUpperCase(Locale.ROOT);
    }

    /** How a citation part resolved. */
    public enum Status {
        /** One paragraph (or several stored under the same number in one chapter). */
        FOUND,
        /** The number is used in more than one chapter and the citation doesn't say which. */
        AMBIGUOUS,
        /** No stored paragraph has that number. */
        NOT_FOUND,
        /** A whole chapter ("Ch IIIA"). */
        CHAPTER,
        /** The preamble. */
        INTRO
    }

    /**
     * One citation part resolved. {@code paragraphs}: what it names (for AMBIGUOUS, every candidate). {@code label}:
     * the paragraph as the prompt labels it, "IV/2" or "2" or "Intro"; {@code address}: as readers see it, with the
     * sub-clause the citation gave, "Ch IV, 2(1)(b)" or "Para 5.1(ii)". Both null unless FOUND or INTRO.
     * {@code clause}: the clause the citation names inside the paragraph, as cited and not yet checked against the
     * paragraph's text ("(1)(b)", "proviso", "(b) second proviso", "explanation 1"); null when it names none.
     * {@link ClauseSpans#find} checks it.
     */
    public record Resolution(Status status, String cited, List<Para> paragraphs, String label, String address, String clause) {
        public Resolution(Status status, String cited, List<Para> paragraphs, String label, String address) {
            this(status, cited, paragraphs, label, address, null);
        }

        public boolean found() { return status == Status.FOUND || status == Status.INTRO; }
    }

    private static final Pattern CHAPTER_NAME = Pattern.compile("^chapter\\s*[-–—]?\\s*([ivxlc]+[a-z]?|\\d{1,2}[a-z]?)\\b",
            Pattern.CASE_INSENSITIVE);
    /** "ch iv", "chapter iiia", "ch 3": a chapter on its own. Keys are lower case. */
    private static final Pattern CHAPTER_ONLY = Pattern.compile("^ch(?:apter)?\\.?\\s*([ivxlc]+[a-z]?|\\d{1,2}[a-z]?|c\\d+)$");
    /** "annex ii", "annexure 2", "appendix a": an annex on its own. Keys are lower case. */
    private static final Pattern ANNEX_ONLY = Pattern.compile("^((?:annex(?:ure)?|appendix)\\s*[-\u2013\u2014]?\\s*(?:[ivxlc]+|\\d{1,2}|[a-z]))$");
    /** "annex ii/3", "annex ii, 3", "annex ii para 3", "annex ii 3". */
    private static final Pattern ANNEX_PREFIX = Pattern.compile(
            "^((?:annex(?:ure)?|appendix)\\s*[-\u2013\u2014]?\\s*(?:[ivxlc]+|\\d{1,2}|[a-z]))\\s*[/,:\\-\u2013\\s]\\s*(?:para(?:graph)?\\.?\\s*)?(\\d.*)$");
    /** "ch iv 2", "ch iv/2", "ch iv-2", "chapter iv: 2". */
    private static final Pattern CHAPTER_PREFIX = Pattern.compile("^ch(?:apter)?\\.?\\s*([ivxlc]+[a-z]?|\\d{1,2}[a-z]?|c\\d+)\\s*[/:,\\-–\\s]\\s*(\\d.*)$");
    /** "iv/2", "iv-2", "iv 2": a Roman chapter number, then the paragraph. */
    private static final Pattern ROMAN_PREFIX = Pattern.compile("^([ivxlc]+[a-z]?)\\s*[/\\-–\\s]\\s*(\\d.*)$");
    /** "4/2", "c1/2": a label {@link #label} wrote for a chapter numbered in figures or named without a number. */
    private static final Pattern LABEL_PREFIX = Pattern.compile("^([a-z0-9]+)\\s*/\\s*(\\d.*)$");
    /** "5.1(ii)" → "5.1" and "(ii)"; anything after (a range's "-5.3") is ignored. */
    private static final Pattern NUMBER = Pattern.compile("^(\\d{1,3}[a-z]{0,2}(?:\\.\\d{1,3}[a-z]?)*)\\s*((?:\\([^()]{1,8}\\)\\s*)*)");
    /** After the number and its clauses: "proviso", "second proviso", "explanation 1", "explanation (ii)". */
    private static final Pattern QUALIFIER = Pattern.compile("^\\s*((?:(?:first|second|third|fourth|fifth)\\s+)?proviso|explanation(?:\\s*\\(?(?:\\d{1,2}|[ivx]{1,4})\\)?)?)(?![a-z0-9])");

    private final Map<String, List<Para>> byNo = new HashMap<>();
    private final Map<String, List<Para>> byChapter = new HashMap<>();
    private final List<Para> all = new ArrayList<>();
    private final Set<String> repeated = new HashSet<>();
    private final String preamble;

    public ParagraphIndex(Collection<Para> paragraphs, String preamble) {
        for (Para p : paragraphs) {
            if (!isRbiText(p.body())) continue;
            all.add(p);
            byNo.computeIfAbsent(key(p.no()), k -> new ArrayList<>()).add(p);
            for (String c : chapterKeys(p)) byChapter.computeIfAbsent(c, k -> new ArrayList<>()).add(p);
        }
        byNo.forEach((k, ps) -> { if (!k.isEmpty() && chapters(ps) > 1) repeated.add(k); });
        this.preamble = isRbiText(preamble) ? preamble : null;
    }

    public static final ParagraphIndex EMPTY = new ParagraphIndex(List.of(), null);

    /** The index of a document loaded with its chapters. */
    public static ParagraphIndex of(com.eqomply.rbisimplify.document.Document d) {
        List<Para> paras = new ArrayList<>();
        for (var c : d.chapters) for (var p : c.paragraphs) paras.add(new Para(p.no, c.code, c.name, p.body));
        return new ParagraphIndex(paras, d.preamble);
    }

    public boolean isEmpty() { return byNo.isEmpty() && preamble == null; }

    /** Every stored paragraph of RBI's text, in the order given. */
    public List<Para> paragraphs() { return Collections.unmodifiableList(all); }

    /** {@link #paragraphs}, then the preamble as a paragraph numbered "Intro" when there is one. */
    public List<Para> paragraphsAndPreamble() {
        List<Para> out = new ArrayList<>(all);
        if (preamble != null) out.add(new Para("Intro", null, null, preamble));
        return out;
    }

    /** True when some paragraph number is used in more than one chapter. */
    public boolean numbersRepeatAcrossChapters() { return !repeated.isEmpty(); }

    /** The paragraph as the AI prompt labels it and a citation names it exactly: "IV/2" when "2" is used in other chapters too, else "2". */
    public String label(Para p) {
        if (p.no() == null || p.no().isBlank()) return null;
        if ("Intro".equals(p.no()) && p.chapterCode() == null) return "Intro";
        if (p.inAnnex() && !key(p.no()).equals(key(p.chapterLabel()))) return p.chapterLabel() + "/" + p.no();
        return repeated.contains(key(p.no())) && p.chapterLabel() != null ? p.chapterLabel() + "/" + p.no() : p.no();
    }

    /** The paragraph as readers see it: "Ch IV, 2" or "Para 5.1", with any sub-clause such as "(1)(b)" added. */
    public String address(Para p, String subClause) {
        String sub = subClause == null ? "" : subClause;
        if ("Intro".equals(p.no()) && p.chapterCode() == null) return "Intro";
        if (p.inAnnex()) return key(p.no()).equals(key(p.chapterLabel())) ? p.chapterLabel() + sub : p.chapterLabel() + ", " + p.no() + sub;
        return repeated.contains(key(p.no())) && p.chapterLabel() != null
                ? "Ch " + p.chapterLabel() + ", " + p.no() + sub : "Para " + p.no() + sub;
    }

    /** The text of every paragraph the citation names; empty when none of them is stored. */
    public List<String> sourcesFor(String citation) {
        return paragraphsFor(citation).stream().map(Para::body).toList();
    }

    /**
     * The paragraphs a citation names, the preamble as a paragraph numbered "Intro"; empty when none is stored. A
     * number used in several chapters gives all of them: use {@link #resolveAll} to tell that apart.
     */
    public List<Para> paragraphsFor(String citation) {
        List<Para> out = new ArrayList<>();
        for (Resolution r : resolveAll(citation)) out.addAll(r.paragraphs());
        return out;
    }

    /**
     * Each part of a citation ("12, 14", "Ch IV, 2; 5.1(ii)") resolved on its own. "Ch IV, 2" is read as paragraph 2 of
     * Chapter IV when that paragraph exists, else as the whole of Chapter IV and paragraph 2.
     */
    public List<Resolution> resolveAll(String citation) {
        List<Resolution> out = new ArrayList<>();
        if (citation == null) return out;
        List<String> parts = new ArrayList<>();
        for (String p : citation.split("[,;]| and ")) if (!key(p).isEmpty()) parts.add(p);
        for (int i = 0; i < parts.size(); i++) {
            String part = parts.get(i);
            boolean chapterAlone = CHAPTER_ONLY.matcher(key(part)).matches() || ANNEX_ONLY.matcher(key(part)).matches();
            if (i + 1 < parts.size() && chapterAlone && NUMBER.matcher(key(parts.get(i + 1))).find()) {
                Resolution joined = resolve(part.strip() + " " + parts.get(i + 1).strip());
                if (joined.status() == Status.FOUND) { out.add(joined); i++; continue; }
            }
            out.add(resolve(part));
        }
        return out;
    }

    /** One citation part: "2", "IV/2", "Ch IV 2(1)", "5.1(ii)", "Ch IIIA" or "Intro". */
    public Resolution resolve(String part) {
        String k = key(part);
        if (k.equals("intro") || k.equals("preamble")) {
            return preamble == null ? new Resolution(Status.NOT_FOUND, part, List.of(), null, null)
                    : new Resolution(Status.INTRO, part, List.of(new Para("Intro", null, null, preamble)), "Intro", "Intro");
        }
        Matcher annexOnly = ANNEX_ONLY.matcher(k);
        if (annexOnly.matches() && !byNo.containsKey(k)) {
            List<Para> ps = byChapter.getOrDefault(annexKey(annexOnly.group(1)), List.of());
            return new Resolution(ps.isEmpty() ? Status.NOT_FOUND : Status.CHAPTER, part, ps, null, null);
        }
        Matcher only = CHAPTER_ONLY.matcher(k);
        if (only.matches()) {
            List<Para> ps = byChapter.getOrDefault(only.group(1), List.of());
            return new Resolution(ps.isEmpty() ? Status.NOT_FOUND : Status.CHAPTER, part, ps, null, null);
        }
        String chapter = null, rest = k;
        Matcher cp = CHAPTER_PREFIX.matcher(k);
        Matcher rp = ROMAN_PREFIX.matcher(k);
        Matcher lp = LABEL_PREFIX.matcher(k);
        Matcher ap = ANNEX_PREFIX.matcher(k);
        if (ap.matches()) { chapter = annexKey(ap.group(1)); rest = ap.group(2).strip(); }
        else if (cp.matches()) { chapter = cp.group(1); rest = cp.group(2).strip(); }
        else if (rp.matches()) { chapter = rp.group(1); rest = rp.group(2).strip(); }
        else if (lp.matches() && byChapter.containsKey(lp.group(1))) { chapter = lp.group(1); rest = lp.group(2).strip(); }
        Matcher n = NUMBER.matcher(rest);
        boolean numbered = n.find();
        String no = numbered ? n.group(1) : rest;
        String sub = numbered ? n.group(2).replace(" ", "") : "";
        String clause = null;
        if (numbered) {
            Matcher q = QUALIFIER.matcher(rest.substring(n.end()));
            String qualifier = q.find() ? q.group(1).replaceAll("\\s+", " ") : null;
            String joined = sub + (qualifier == null ? "" : (sub.isEmpty() ? "" : " ") + qualifier);
            clause = joined.isEmpty() ? null : joined;
        }
        List<Para> candidates = candidates(rest, no, sub);
        if (chapter != null) {
            String c = chapter;
            candidates = candidates.stream().filter(p -> chapterKeys(p).contains(c)).toList();
        }
        if (candidates.isEmpty()) return new Resolution(Status.NOT_FOUND, part, List.of(), null, null);
        if (chapters(candidates) > 1) return new Resolution(Status.AMBIGUOUS, part, candidates, null, null);
        Para first = candidates.get(0);
        // A sub-clause stored as its own paragraph ("41(1)") is already in the number.
        boolean subStored = key(first.no()).replace(" ", "").equals(no + sub);
        String shownSub = subStored ? "" : sub;
        String inParagraph = subStored ? (clause == null ? null : clause.substring(sub.length()).strip()) : clause;
        return new Resolution(Status.FOUND, part, candidates, label(first), address(first, shownSub),
                inParagraph == null || inParagraph.isEmpty() ? null : inParagraph);
    }

    /** The stored paragraphs under "41(1)", else "41", else for a dotted "5.1" the "5" an older reading stored it under. */
    private List<Para> candidates(String rest, String no, String sub) {
        List<Para> found = byNo.get(no + sub);
        if (found == null) found = byNo.get(rest);
        if (found == null) found = byNo.get(no);
        if (found == null && no.contains(".")) found = byNo.get(no.substring(0, no.indexOf('.')));
        return found == null ? List.of() : found;
    }

    private static int chapters(List<Para> ps) {
        Set<String> cs = new HashSet<>();
        for (Para p : ps) cs.add(Objects.toString(p.chapterCode(), "") + "|" + Objects.toString(p.chapterName(), ""));
        return cs.size();
    }

    /** "annex ii" for "annex - ii", "annexure 2" as "annexure 2": how an annex is looked up. */
    private static String annexKey(String cited) {
        String label = annexLabel(cited);
        return (label == null ? cited : label.toLowerCase(Locale.ROOT)).replace("annexure", "annex");
    }

    private static List<String> chapterKeys(Para p) {
        List<String> keys = new ArrayList<>();
        String annex = annexLabel(p.chapterName());
        if (annex != null) keys.add(annex.toLowerCase(Locale.ROOT).replace("annexure", "annex"));
        if (p.chapterCode() != null) keys.add(p.chapterCode().strip().toLowerCase(Locale.ROOT));
        if (p.chapterName() != null) {
            String n = p.chapterName().strip().toLowerCase(Locale.ROOT);
            if (n.startsWith("chapter ")) keys.add(n.substring(8).split("[\\s:–-]+")[0]);
        }
        return keys;
    }

    /** A paragraph number as citations are compared: "Para 12." and "12" are the same. */
    public static String key(String no) {
        return no == null ? "" : no.toLowerCase(Locale.ROOT).replaceFirst("^(para(graph)?\\.?\\s*)", "")
                .replaceAll("[\\s.]+$", "").replaceAll("\\s+", " ").strip();
    }

    private static boolean isRbiText(String body) {
        return body != null && !body.isBlank() && !body.stripLeading().toLowerCase(Locale.ROOT).startsWith("in short");
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(34)
    public static final class Description extends PartDescription {
        public Description() {
            super("clause-address", "Clause addresses",
                    "Simplify with AI, the morning trust check, the re-anchor job and the review screen: every citation of a paragraph.",
                    List.of(
                            "A paragraph keeps its whole number: \"5.1\", \"5.1.2\" and \"12A\" are paragraphs of their own.",
                            "When a document uses the same number in more than one chapter, the AI is shown that paragraph as \"IV/2\" and must cite it so. A number used once is shown and cited as it is.",
                            "A citation may name the chapter as \"IV/2\", \"IV-2\", \"Ch IV, 2\" or \"Chapter IV: 2\"; a chapter numbered in figures as \"4/2\", and one named without a number by its code, as \"c1/2\". A sub-clause such as \"(1)(b)\" stays in the address.",
                            "A bare number used in only one chapter is that paragraph. Used in several, the citation is ambiguous: an AI duty citing it is dropped and counted, never guessed.",
                            "Readers see the address as \"Ch IV, 2(1)(b)\" or \"Para 5.1\".",
                            "\"Intro\" is the preamble, and \"Ch IIIA\" on its own is the whole chapter.",
                            "A dotted number such as \"5.1\" that isn't stored falls back to \"5\", where documents read before dotted numbers were kept whole hold it.",
                            "A paragraph whose stored text starts \"In short\" is an editor's summary: a duty may cite it, but it is never quoted as RBI's words."),
                    List.of(
                            "A chapter is told apart by the number in its name (\"Chapter IV\"). A chapter named without a number is told apart by its own code.",
                            "Duties stored before chapters were told apart keep their bare citation; the re-anchor job finds their chapter from the stored quote, and hides the quote until then."));
        }
    }
}
