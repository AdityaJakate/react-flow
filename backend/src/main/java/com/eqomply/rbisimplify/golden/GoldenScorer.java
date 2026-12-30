package com.eqomply.rbisimplify.golden;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.eqomply.rbisimplify.obligation.ClauseSpans;
import com.eqomply.rbisimplify.obligation.MeaningWords;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Scores the register's duties of the hand-checked documents against the hand-checked set. Pairs a stored duty with
 * a gold duty when its quote holds the gold sentence (every piece, in order), else when its quoted sentence shares at
 * least 80% of its words with the gold sentence or is a part of it at least 8 words long, else when it cites the same paragraph and its title and plain line
 * share at least half their words with the gold duty's plain line and sentence. Closest pairs first, each duty used
 * once. A stored duty whose own quoted sentence is one the labeller marked as not a duty, and that pairs with no gold
 * duty by its sentence, is counted wrong. Scores are percentages, null when there is nothing to count. Pure.
 */
public final class GoldenScorer {
    private GoldenScorer() {}

    static final double SENTENCE_OVERLAP = 0.8;
    static final double DUTY_OVERLAP = 0.5;
    /** A quoted sentence this long or longer that is part of a gold sentence counts as the same sentence. */
    static final int PART_MIN_WORDS = 8;

    /** The AI checker is kept only if it catches at least this share of the gold mismatches the rules miss. */
    public static final double CHECKER_KEEP_AT_LEAST = 30.0;

    /**
     * A duty as the register holds it. {@code quoteSentence}: the quoted sentence, the whole quote when none was placed.
     * {@code rulesFlagged}: one of its automatic checks is false; {@code checker}: the AI checker's latest answer, or null.
     */
    public record StoredDuty(String code, String para, String title, String plain, String quote, String quoteSentence, String dueText,
                             boolean rulesFlagged, String checker, String clause) {
        public StoredDuty(String code, String para, String title, String plain, String quote, String quoteSentence, String dueText) {
            this(code, para, title, plain, quote, quoteSentence, dueText, false, null, null);
        }

        public StoredDuty(String code, String para, String title, String plain, String quote, String quoteSentence, String dueText,
                          boolean rulesFlagged, String checker) {
            this(code, para, title, plain, quote, quoteSentence, dueText, rulesFlagged, checker, null);
        }

        boolean checkerDoubts() { return "partly".equals(checker) || "does_not_support".equals(checker); }
    }

    /**
     * The AI checker against the hand-checked set. A gold mismatch is a stored duty the labeller marked as not a duty,
     * or paired with a gold duty but citing another paragraph or not keeping its meaning words. {@code rulesMissed}:
     * mismatches none of whose automatic checks is false; {@code checkedByChecker}: those the checker answered;
     * {@code checkerFlagged}: those it said partly or does not support. {@code catchRate}: flagged of checked, percent,
     * null when the checker answered none. {@code kept}: the catch rate is at least {@code keepAtLeast}; null when unknown.
     */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record CheckerScore(Double catchRate, int rulesMissed, int checkedByChecker, int checkerFlagged, double keepAtLeast,
                               Boolean kept) {
        static final CheckerScore ZERO = of(0, 0, 0);

        static CheckerScore of(int missed, int checked, int flagged) {
            Double rate = percent(flagged, checked);
            return new CheckerScore(rate, missed, checked, flagged, CHECKER_KEEP_AT_LEAST, rate == null ? null : rate >= CHECKER_KEEP_AT_LEAST);
        }

        CheckerScore plus(CheckerScore o) {
            return of(rulesMissed + o.rulesMissed, checkedByChecker + o.checkedByChecker, checkerFlagged + o.checkerFlagged);
        }
    }

    /**
     * The measures, percent 0 to 100 with one decimal, or null when there was nothing to count. {@code citationAccuracy}
     * compares paragraphs (as it always has); {@code clauseAccuracy} is a separate, stricter measure over the pairs whose
     * gold duty names a clause.
     */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    @JsonPropertyOrder({"recall", "precision", "citationAccuracy", "clauseAccuracy", "spanExact", "meaningKept", "dueAgreement"})
    public record Scores(Double recall, Double precision, Double citationAccuracy, Double spanExact, Double meaningKept,
                         Double dueAgreement, Double clauseAccuracy) {
        /** Without the clause measure (not measured). */
        public Scores(Double recall, Double precision, Double citationAccuracy, Double spanExact, Double meaningKept, Double dueAgreement) {
            this(recall, precision, citationAccuracy, spanExact, meaningKept, dueAgreement, null);
        }

        /** The measures by name, in the order the admin page lists them. */
        public Map<String, Double> byName() {
            Map<String, Double> m = new LinkedHashMap<>();
            m.put("recall", recall); m.put("precision", precision); m.put("citationAccuracy", citationAccuracy);
            m.put("clauseAccuracy", clauseAccuracy);
            m.put("spanExact", spanExact); m.put("meaningKept", meaningKept); m.put("dueAgreement", dueAgreement);
            return m;
        }
    }

    /**
     * What was counted. {@code matched}: pairs; {@code citationRight}, {@code spanExact}: pairs that cite the gold
     * paragraph, quote exactly the gold sentence; {@code meaningChecked} / {@code meaningKept}: pairs whose gold sentence
     * has meaning words to check, and those whose plain line keeps them; {@code goldWithDue} / {@code dueAgrees}: pairs
     * whose gold duty has a due wording, and those whose stored due wording contains it; {@code storedNotDuty}: stored
     * duties whose quoted sentence the labeller marked as not a duty; {@code clauseChecked} / {@code clauseRight}: pairs
     * whose gold duty names a clause, and those that cite the gold paragraph with that clause (or one inside it).
     */
    public record Counts(int goldDuties, int storedDuties, int matched, int citationRight, int spanExact, int meaningChecked,
                         int meaningKept, int goldWithDue, int dueAgrees, int storedNotDuty, int clauseChecked, int clauseRight) {
        static final Counts ZERO = new Counts(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

        Counts plus(Counts o) {
            return new Counts(goldDuties + o.goldDuties, storedDuties + o.storedDuties, matched + o.matched,
                    citationRight + o.citationRight, spanExact + o.spanExact, meaningChecked + o.meaningChecked,
                    meaningKept + o.meaningKept, goldWithDue + o.goldWithDue, dueAgrees + o.dueAgrees, storedNotDuty + o.storedNotDuty,
                    clauseChecked + o.clauseChecked, clauseRight + o.clauseRight);
        }

        Scores scores() {
            return new Scores(percent(matched, goldDuties), percent(matched, storedDuties), percent(citationRight, matched),
                    percent(spanExact, matched), percent(meaningKept, meaningChecked), percent(dueAgrees, goldWithDue),
                    percent(clauseRight, clauseChecked));
        }
    }

    /** One pair, for a person to spot-check. {@code how}: "quote holds the sentence", "same sentence" or "same paragraph". */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Pair(String gold, String stored, String how, boolean citationRight, boolean spanExact, Boolean meaningKept,
                       Boolean dueAgrees, Boolean clauseRight) {
        public Pair(String gold, String stored, String how, boolean citationRight, boolean spanExact, Boolean meaningKept, Boolean dueAgrees) {
            this(gold, stored, how, citationRight, spanExact, meaningKept, dueAgrees, null);
        }
    }

    /**
     * One document's score. {@code complete} false and {@code fragments} above 0 say how far to trust it: part of RBI's
     * text was not labelled, or some gold sentences leave words out.
     */
    public record DocumentScore(String code, String title, boolean complete, List<String> gaps, int fragments, int goldDuties,
                                int storedDuties, int matched, Counts counts, Scores scores, List<Pair> pairs,
                                List<String> goldMissed, List<String> storedUnmatched, List<String> storedNotDuty, CheckerScore checker) {}

    /**
     * A whole score. {@code overall}: every scored document's counts added up; {@code overallComplete}: only documents
     * whose hand-check file is complete. {@code documentsNotInRegister}: hand-checked documents this register doesn't
     * hold, which are left out of every score.
     */
    public record Result(Scores overall, Counts overallCounts, Scores overallComplete, Counts overallCompleteCounts,
                         List<DocumentScore> documents, List<String> documentsNotInRegister, List<String> labelledBy,
                         boolean labelledByAi, int goldenFiles, CheckerScore checker) {
        /** Without the AI checker's score (nothing to count). */
        public Result(Scores overall, Counts overallCounts, Scores overallComplete, Counts overallCompleteCounts,
                      List<DocumentScore> documents, List<String> documentsNotInRegister, List<String> labelledBy,
                      boolean labelledByAi, int goldenFiles) {
            this(overall, overallCounts, overallComplete, overallCompleteCounts, documents, documentsNotInRegister, labelledBy,
                    labelledByAi, goldenFiles, CheckerScore.ZERO);
        }
    }

    /**
     * @param files    the hand-check files
     * @param titles   the register's documents among them, code to title; documents not here are not scored
     * @param register the register's live duties, by document code
     */
    public static Result score(List<GoldenFile> files, Map<String, String> titles, Map<String, List<StoredDuty>> register) {
        List<DocumentScore> docs = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        Counts all = Counts.ZERO, complete = Counts.ZERO;
        CheckerScore checker = CheckerScore.ZERO;
        for (GoldenFile f : files.stream().sorted(Comparator.comparing(GoldenFile::document)).toList()) {
            if (!titles.containsKey(f.document())) { missing.add(f.document()); continue; }
            DocumentScore d = scoreDocument(f, titles.get(f.document()), register.getOrDefault(f.document(), List.of()));
            docs.add(d);
            all = all.plus(d.counts());
            checker = checker.plus(d.checker());
            if (d.complete()) complete = complete.plus(d.counts());
        }
        Set<String> by = new TreeSet<>();
        for (GoldenFile f : files) if (f.labelledBy() != null && !f.labelledBy().isBlank()) by.add(f.labelledBy().strip());
        boolean ai = by.stream().anyMatch(GoldenScorer::saysAi);
        return new Result(all.scores(), all, complete.scores(), complete, docs, missing, List.copyOf(by), ai, files.size(), checker);
    }

    /** "Compliance expert agent (AI), not a person" says an AI labelled it. */
    static boolean saysAi(String labelledBy) {
        String s = labelledBy.toLowerCase(Locale.ROOT);
        return s.matches(".*\\bai\\b.*") || s.contains("not a person");
    }

    /** One candidate pairing and how close it is: higher tiers first, then the closer words. */
    private record Candidate(int gold, int stored, int tier, double closeness) {
        double rank() { return tier * 2 + closeness; }
    }

    static DocumentScore scoreDocument(GoldenFile f, String title, List<StoredDuty> stored) {
        List<GoldenFile.GoldDuty> gold = f.duties();
        List<GoldenText.Address> goldPlace = gold.stream().map(g -> GoldenText.goldAddress(g.chapter(), g.para(), g.clause())).toList();
        List<Set<String>> goldSentenceWords = gold.stream().map(g -> GoldenText.tokens(g.sentence())).toList();
        List<Set<String>> goldDutyWords = gold.stream().map(g -> GoldenText.tokens(g.mustDo(), g.sentence())).toList();

        // A stored duty whose own sentence is a labelled non-duty, and no gold sentence, is a wrong duty.
        List<String> notDutyCodes = new ArrayList<>();
        boolean[] excluded = new boolean[stored.size()];
        for (int s = 0; s < stored.size(); s++) {
            StoredDuty sd = stored.get(s);
            Set<String> sentenceWords = GoldenText.tokens(sd.quoteSentence());
            boolean isNotDuty = f.notDuties().stream().anyMatch(n -> sentenceMatches(sd.quoteSentence(), sentenceWords, n.sentence(),
                    GoldenText.tokens(n.sentence())));
            if (!isNotDuty) continue;
            boolean isDuty = false;
            for (int g = 0; g < gold.size() && !isDuty; g++) {
                isDuty = sentenceMatches(sd.quoteSentence(), sentenceWords, gold.get(g).sentence(), goldSentenceWords.get(g));
            }
            if (!isDuty) { excluded[s] = true; notDutyCodes.add(sd.code()); }
        }

        List<Candidate> candidates = new ArrayList<>();
        for (int s = 0; s < stored.size(); s++) {
            if (excluded[s]) continue;
            StoredDuty sd = stored.get(s);
            Set<String> sentenceWords = GoldenText.tokens(sd.quoteSentence());
            Set<String> dutyWords = GoldenText.tokens(sd.title(), sd.plain());
            for (int g = 0; g < gold.size(); g++) {
                GoldenFile.GoldDuty gd = gold.get(g);
                double sentence = GoldenText.jaccard(sentenceWords, goldSentenceWords.get(g));
                double duty = GoldenText.jaccard(dutyWords, goldDutyWords.get(g));
                if (GoldenText.containsInOrder(sd.quote(), gd.sentence())) {
                    candidates.add(new Candidate(g, s, 3, (sentence + duty) / 2));
                } else if (sentence >= SENTENCE_OVERLAP || partOf(sd.quoteSentence(), sentenceWords, gd.sentence())) {
                    candidates.add(new Candidate(g, s, 2, sentence));
                } else if (duty >= DUTY_OVERLAP && GoldenText.cites(sd.para(), goldPlace.get(g))) {
                    candidates.add(new Candidate(g, s, 1, duty));
                }
            }
        }
        candidates.sort(Comparator.comparingDouble(Candidate::rank).reversed()
                .thenComparingInt(Candidate::gold).thenComparingInt(Candidate::stored));

        boolean[] goldUsed = new boolean[gold.size()], storedUsed = new boolean[stored.size()];
        List<Pair> pairs = new ArrayList<>();
        int citation = 0, span = 0, meaningChecked = 0, meaningKept = 0, withDue = 0, dueAgrees = 0, clauseChecked = 0, clauseRight = 0;
        for (Candidate c : candidates) {
            if (goldUsed[c.gold()] || storedUsed[c.stored()]) continue;
            goldUsed[c.gold()] = true;
            storedUsed[c.stored()] = true;
            GoldenFile.GoldDuty gd = gold.get(c.gold());
            StoredDuty sd = stored.get(c.stored());
            boolean cites = GoldenText.cites(sd.para(), goldPlace.get(c.gold()));
            boolean exact = GoldenText.sameSpan(sd.quoteSentence(), gd.sentence());
            Boolean kept = meaningKept(gd, sd);
            Boolean due = gd.due() == null || gd.due().isBlank() ? null
                    : !GoldenText.normalise(sd.dueText()).isEmpty() && GoldenText.normalise(sd.dueText()).contains(GoldenText.normalise(gd.due()));
            Boolean clause = clauseRight(gd.clause(), cites, sd.clause());
            if (clause != null) { clauseChecked++; if (clause) clauseRight++; }
            if (cites) citation++;
            if (exact) span++;
            if (kept != null) { meaningChecked++; if (kept) meaningKept++; }
            if (due != null) { withDue++; if (due) dueAgrees++; }
            pairs.add(new Pair(gd.id(), sd.code(), c.tier() == 3 ? "quote holds the sentence" : c.tier() == 2 ? "same sentence" : "same paragraph",
                    cites, exact, kept, due, clause));
        }
        List<String> missed = new ArrayList<>();
        for (int g = 0; g < gold.size(); g++) if (!goldUsed[g]) missed.add(gold.get(g).id());
        List<String> unmatched = new ArrayList<>();
        for (int s = 0; s < stored.size(); s++) if (!storedUsed[s]) unmatched.add(stored.get(s).code());

        Counts counts = new Counts(gold.size(), stored.size(), pairs.size(), citation, span, meaningChecked, meaningKept, withDue,
                dueAgrees, notDutyCodes.size(), clauseChecked, clauseRight);
        Set<String> mismatched = new LinkedHashSet<>(notDutyCodes);
        for (Pair p : pairs) if (!p.citationRight() || Boolean.FALSE.equals(p.meaningKept())) mismatched.add(p.stored());
        int rulesMissed = 0, checked = 0, flagged = 0;
        for (StoredDuty sd : stored) {
            if (!mismatched.contains(sd.code()) || sd.rulesFlagged()) continue;
            rulesMissed++;
            if (sd.checker() == null) continue;
            checked++;
            if (sd.checkerDoubts()) flagged++;
        }
        int fragments = (int) gold.stream().filter(GoldenFile.GoldDuty::fragment).count();
        return new DocumentScore(f.document(), title, f.isComplete(), f.gaps(), fragments, gold.size(), stored.size(), pairs.size(),
                counts, counts.scores(), pairs, missed, unmatched, notDutyCodes, CheckerScore.of(rulesMissed, checked, flagged));
    }

    /**
     * The quoted sentence holds the other sentence, is a part of it at least 8 words long, or they share at least 80% of
     * their words.
     */
    private static boolean sentenceMatches(String quoteSentence, Set<String> quoteWords, String sentence, Set<String> sentenceWords) {
        if (sentence == null || sentence.isBlank() || quoteSentence == null || quoteSentence.isBlank()) return false;
        return GoldenText.containsInOrder(quoteSentence, sentence) || partOf(quoteSentence, quoteWords, sentence)
                || GoldenText.jaccard(quoteWords, sentenceWords) >= SENTENCE_OVERLAP;
    }

    /**
     * The quoted sentence, at least 8 words long, is found inside the gold sentence: the labeller copied a heading or a
     * lead-in with it, or the AI quoted one clause of a longer sentence.
     */
    static boolean partOf(String quoteSentence, Set<String> quoteWords, String goldSentence) {
        return quoteSentence != null && quoteWords.size() >= PART_MIN_WORDS && GoldenText.containsInOrder(goldSentence, quoteSentence);
    }

    /**
     * The automatic meaning-word check run on the gold sentence (RBI's words as labelled, with its conditions) and the
     * stored duty's title and plain line. Null when the sentence has no meaning words to keep.
     */
    static Boolean meaningKept(GoldenFile.GoldDuty gd, StoredDuty sd) {
        String sentence = gd.sentence() + (gd.conditions().isEmpty() ? "" : " " + String.join(" ", gd.conditions()));
        MeaningWords.Result r = MeaningWords.check(sentence.replace(GoldenText.GAP, " ").replace("\u2026", " "), sd.title(), sd.plain());
        if (r.passed() == null || r.found().isEmpty()) return null;
        return r.passed();
    }

    /**
     * The clause measure for one pair: null when the gold duty names no clause (or only a note, which is not read as a
     * clause); else true when the stored duty cites the gold paragraph and its clause is the gold clause or one inside it.
     */
    static Boolean clauseRight(String goldClause, boolean citesParagraph, String storedClause) {
        String g = ClauseSpans.normalise(goldClause);
        if (g.isEmpty() || g.startsWith("note")) return null;
        if (!citesParagraph) return false;
        String s = ClauseSpans.normalise(storedClause);
        return s.equals(g) || s.startsWith(g + "(") || s.startsWith(g + " ");
    }

    static Double percent(int part, int whole) {
        return whole == 0 ? null : Math.round(1000.0 * part / whole) / 10.0;
    }

    /** What the admin's How it works page says about the scorer. Keep it true when the rules above change. */
    @Component
    @Order(80)
    public static final class Description extends PartDescription {
        public Description() {
            super("golden-scorer", "Scoring the register against the hand-checked set",
                    "Admin > Accuracy, Score now (the golden-score job), and a test that fails when a score drops.",
                    List.of(
                            "The hand-checked set is one file per document listing every duty RBI's text sets (its exact sentence, paragraph, a plain line and any due wording) and sentences that look like duties but are not.",
                            "Only hand-checked documents that are in the register are scored; the others are listed as not in the register.",
                            "Words are compared ignoring letter case, spacing, quote marks, dash kinds, footnote marks and Rs. for ₹. A gold sentence with \" ... \" counts as found when every piece is found in order.",
                            "A register duty is paired with a gold duty when its quote holds the gold sentence; else when its quoted sentence shares at least 80% of its words with the gold sentence, or is a part of it at least 8 words long; else when it cites the same paragraph and its title and plain line share at least half their words with the gold duty's. Closest pairs first, each duty paired once.",
                            "A register duty whose own quoted sentence is one marked as not a duty, and no gold sentence, counts as wrong.",
                            "Recall: gold duties paired, of all gold duties. Precision: register duties paired, of all register duties. Citation accuracy: pairs citing the gold duty's paragraph. Clause accuracy, a separate measure: of the pairs whose gold duty names a clause, those citing that paragraph with that clause or one inside it (\"(1)(b)\" counts for \"(1)\"; \"Proviso\" and \"proviso\" are the same). Exact span: pairs whose quoted sentence is the gold sentence. Meaning kept: pairs whose plain line keeps the gold sentence's meaning words. Due agreement: pairs whose due wording holds the gold duty's.",
                            "Scores are percentages over all scored documents together, and again over only the documents whose hand-check file is complete; each document also has its own, with how many gold and register duties it has.",
                            "Checker catch rate: of the register duties that are wrong against the set (marked not a duty, or citing another paragraph or dropping a meaning word) and that no automatic check flagged, the share the AI checker said partly or does not support. The checker is kept only if this is at least 30%."),
                    List.of(
                            "The set was labelled by an AI compliance agent, not a person, so it can be wrong too; a person should spot-check it.",
                            "A file marked incomplete leaves part of RBI's text unlabelled, so that document's precision reads low: register duties from the unlabelled part count as unpaired.",
                            "Pairing goes by words, not meaning: a duty quoting a whole paragraph can pair with any gold duty in it.",
                            "Citation accuracy forgives a citation without a chapter, since one only names a chapter when numbers repeat.",
                            "Clause accuracy leaves out gold clauses that are notes (\"Note (1)\"), which are not read as clauses; a duty placed before clauses were read has no clause until the re-anchor job runs."));
        }
    }
}
