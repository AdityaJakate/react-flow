package com.eqomply.rbisimplify.definition;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.eqomply.rbisimplify.obligation.ClauseSpans;
import com.eqomply.rbisimplify.obligation.QuoteSpan;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the terms a document defines, in RBI's words: '"X" means ...', '"X" shall mean ...', '"X" includes ...',
 * '"X" and "Y" mean ...' and 'X refers to ...', from the Preliminary chapter, a paragraph headed or worded as the
 * definitions ("In these Directions, unless the context otherwise requires"), and footnotes where they are stored. Each
 * definition is the clause it starts ("(iv) "Board" means ..."), else its sentence. Also says whether a duty's words use
 * a term ({@link #uses}). Pure.
 */
public final class DefinitionParser {
    private DefinitionParser() {}

    /** One stored paragraph, or one footnote ({@code footnote} true: {@code body} is the note). */
    public record Source(String no, String chapterCode, String chapterName, String heading, String body, boolean footnote) {}

    /**
     * One definition: the term as RBI writes it, the paragraph ({@code no}, chapter) and the clause it is in (null for
     * none), its offsets in that paragraph's text and its words.
     */
    public record Definition(String term, String no, String chapterCode, String chapterName, String clause, int start, int end,
                             String text, boolean footnote) {
        /** SHA-256 of the definition's words, spacing ignored: what tells a changed definition from one read again. */
        public String sha() { return QuoteSpan.sha(text.replaceAll("\\s+", " ").strip()); }
    }

    private static final String Q_OPEN = "[\"\u201c\u201d'\u2018\u2019]";
    private static final String TERM_Q = Q_OPEN + "([^\"\u201c\u201d\u2018\u2019\\n]{1,80}?)" + Q_OPEN;
    private static final String MARKERS = "(?:(?:\\([0-9A-Za-z]{1,6}\\)|[a-z]{1,4}[.)]|\\d{1,2}[.)])\\s*)*";
    private static final String VERB = "(?:shall\\s+)?(?:means?|mean|includes?|include|refers?\\s+to|(?:shall\\s+)?ha(?:s|ve)\\s+the\\s+(?:same\\s+)?meaning)\\b";
    private static final Pattern QUOTED = Pattern.compile("^\\s*" + MARKERS + "(" + TERM_Q + "(?:\\s*(?:,|or|and|/)\\s*" + TERM_Q + ")*)"
            + "\\s*(?:\\([^)]{1,40}\\))?\\s*,?\\s*" + VERB, Pattern.CASE_INSENSITIVE);
    private static final Pattern ONE_TERM = Pattern.compile(TERM_Q);
    private static final Pattern REFERS = Pattern.compile("^\\s*" + MARKERS + "([A-Z][A-Za-z\\-]*(?:\\s+[A-Za-z][A-Za-z\\-]*){0,5})\\s+refers?\\s+to\\b");
    private static final Set<String> NOT_A_TERM = Set.of("this", "these", "that", "it", "the", "such", "reference", "any", "each", "every", "a", "an");
    private static final Pattern DEFINITIONS_PLACE = Pattern.compile("(?i)preliminary|definitions?|interpretation");
    private static final Pattern DEFINITIONS_WORDS = Pattern.compile(
            "(?i)unless the context otherwise requires|^\\s*(?:\\d+[.)]?\\s*)?definitions?\\b|for the purposes? of these (?:directions|guidelines|instructions)[^.]{0,40}(?:means|shall mean)");

    /** True for a paragraph that holds definitions: in the Preliminary chapter, headed or worded as the definitions. */
    public static boolean definitionsPlace(Source s) {
        if (s.footnote()) return true;
        if (s.chapterName() != null && DEFINITIONS_PLACE.matcher(s.chapterName()).find()) return true;
        if (s.heading() != null && DEFINITIONS_PLACE.matcher(s.heading()).find()) return true;
        return s.body() != null && DEFINITIONS_WORDS.matcher(s.body()).find();
    }

    /** Every definition in these paragraphs and footnotes, each term once (its first definition), in text order. */
    public static List<Definition> parse(List<Source> sources) {
        Map<String, Definition> byTerm = new LinkedHashMap<>();
        for (Source s : sources) {
            if (s.body() == null || s.body().isBlank() || !definitionsPlace(s)) continue;
            for (Definition d : in(s)) byTerm.putIfAbsent(d.term().toLowerCase(Locale.ROOT), d);
        }
        return List.copyOf(byTerm.values());
    }

    /** The definitions one paragraph (or footnote) holds. */
    static List<Definition> in(Source s) {
        String body = s.body();
        List<ClauseSpans.ClauseSpan> clauses = ClauseSpans.of(body);
        TreeSet<Integer> starts = new TreeSet<>();
        starts.add(0);
        for (ClauseSpans.ClauseSpan c : clauses) starts.add(c.start());
        Matcher br = Pattern.compile("(?:\\n|[.;:]\\s+)(?=\\S)").matcher(body);
        while (br.find()) starts.add(br.end());
        List<Definition> out = new ArrayList<>();
        int coveredTo = -1;
        for (int at : starts) {
            if (at < coveredTo) continue;
            String rest = body.substring(at);
            List<String> terms = new ArrayList<>();
            Matcher q = QUOTED.matcher(rest);
            if (q.find()) {
                Matcher t = ONE_TERM.matcher(q.group(1));
                while (t.find()) terms.add(clean(t.group(1)));
            } else {
                Matcher r = REFERS.matcher(rest);
                if (r.find() && !NOT_A_TERM.contains(r.group(1).split("\\s+")[0].toLowerCase(Locale.ROOT))) terms.add(clean(r.group(1)));
            }
            terms.removeIf(t -> t.isEmpty() || t.length() > 80);
            if (terms.isEmpty()) continue;
            ClauseSpans.ClauseSpan clause = clauseStartingAt(clauses, at);
            int end = clause != null ? clause.end() : sentenceEnd(body, at);
            String text = body.substring(at, end).strip();
            for (String term : terms) out.add(new Definition(term, s.no(), s.chapterCode(), s.chapterName(), clause == null ? null : clause.label(),
                    at, end, text, s.footnote()));
            coveredTo = clause != null ? end : at + 1;
        }
        return out;
    }

    /** The innermost clause that starts at {@code at} (its marker), or null. */
    private static ClauseSpans.ClauseSpan clauseStartingAt(List<ClauseSpans.ClauseSpan> clauses, int at) {
        ClauseSpans.ClauseSpan best = null;
        for (ClauseSpans.ClauseSpan c : clauses) if (c.start() == at && (best == null || c.depth() > best.depth())) best = c;
        if (best == null) return null;
        // A clause with clauses of its own ("(1) In these Directions ... (i) "Board" means") is not one definition.
        for (ClauseSpans.ClauseSpan c : clauses) if (c != best && best.contains(c.start(), c.end()) && c.start() > best.start()) return null;
        return best;
    }

    private static int sentenceEnd(String body, int at) {
        Matcher m = Pattern.compile("\\.(?=\\s+[A-Z(\"\u201c]|\\s*$)|\\n|;\\s*\\n").matcher(body);
        return m.find(at) ? Math.min(body.length(), m.end()) : body.length();
    }

    private static String clean(String term) {
        return term.replaceAll("\\s+", " ").strip();
    }

    // ---- which terms a duty uses ----

    /**
     * True when {@code text} uses {@code term} as a whole word or phrase (a plural "s" or "es", or "ies" for a final "y",
     * allowed). A one-word term is matched as RBI writes it, with only its first letter's case free ("Board" is not
     * "board"); a phrase or an all-capitals term in any case.
     */
    public static boolean uses(String text, String term) {
        if (text == null || term == null || term.isBlank()) return false;
        return pattern(term).matcher(text.replace('\u00a0', ' ')).find();
    }

    private static final Map<String, Pattern> PATTERNS = Collections.synchronizedMap(new LinkedHashMap<>(256, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Pattern> e) { return size() > 2000; }
    });

    private static Pattern pattern(String term) {
        return PATTERNS.computeIfAbsent(term, t -> {
            String strip = t.strip();
            String[] words = strip.split("\\s+");
            boolean acronym = strip.equals(strip.toUpperCase(Locale.ROOT)) && strip.chars().anyMatch(Character::isLetter);
            boolean oneWord = words.length == 1 && !acronym;
            StringBuilder b = new StringBuilder("(?<![A-Za-z0-9])");
            for (int i = 0; i < words.length; i++) {
                if (i > 0) b.append("[\\s\\-]+");
                String w = words[i];
                boolean last = i == words.length - 1;
                String stem = last && w.length() > 2 && w.endsWith("y") && !acronym ? w.substring(0, w.length() - 1) : w;
                if (oneWord && Character.isLowerCase(stem.charAt(0))) {
                    // A lower-case term may start a sentence with a capital.
                    b.append('[').append(Character.toUpperCase(stem.charAt(0))).append(stem.charAt(0)).append(']')
                            .append(Pattern.quote(stem.substring(1)));
                } else b.append(stem.length() == 0 ? "" : Pattern.quote(stem));
                if (last) b.append(stem.equals(w) ? (w.endsWith("s") ? "" : "(?:s|es)?") : "(?:y|ies)");
            }
            b.append("(?![A-Za-z0-9])");
            return oneWord ? Pattern.compile(b.toString()) : Pattern.compile(b.toString(), Pattern.CASE_INSENSITIVE);
        });
    }

    /** The terms {@code texts} use, in the order given. */
    public static List<String> termsUsed(Collection<String> terms, String... texts) {
        List<String> out = new ArrayList<>();
        for (String t : terms) {
            for (String text : texts) if (uses(text, t)) { out.add(t); break; }
        }
        return out;
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(53)
    public static final class Description extends PartDescription {
        public Description() {
            super("defined-terms", "Defined terms",
                    "After each AI reading, when RBI's text changes (a new version), and the daily read-defined-terms job; the reader and the review screen show each term's definition.",
                    List.of(
                            "Definitions are read from the Preliminary chapter, from a paragraph headed \"Definitions\" or \"Interpretation\", from one worded \"unless the context otherwise requires\", and from footnotes where they are stored.",
                            "A definition is '\"X\" means ...', '\"X\" shall mean ...', '\"X\" includes ...', '\"X\" has the same meaning ...', '\"X\" and \"Y\" mean ...' or 'X refers to ...', at the start of a clause or a sentence.",
                            "Each definition is the clause it starts, such as \"(iv) \\\"Board\\\" means ...\", else its sentence. Its address is the paragraph with that clause: \"Ch I, 3(1)(iv)\". A term defined twice keeps its first definition.",
                            "A duty uses a term when its quote or plain line holds it as a whole word or phrase; plurals count. A one-word term such as \"Board\" counts only with its capital, so \"board\" in ordinary words doesn't; a phrase or an all-capitals term counts in any case.",
                            "A duty of an amendment can use the terms of the document it amends.",
                            "When the words of a definition change (a new reading of RBI's page or an amendment), every duty using that term goes back to \"to check\": a checked one gets a review row with the reason \"A definition it uses changed\", so no editor's work is lost. A spacing-only change is no change. A definition that is deleted does the same. On a reading that no change of RBI's text caused (the daily job, an AI reading), a definition whose stored words still stand in the text was only read differently, so it is updated without sending any duty back."),
                    List.of(
                            "Terms defined only by reference to an Act (\"terms not defined here have the meaning in the Act\") are not read.",
                            "A term defined inside an ordinary sentence (\"the Reserve Bank of India (RBI)\") is not read as a definition.",
                            "Matching is by words, so a term used in another sense still links the duty to its definition."));
        }
    }
}
