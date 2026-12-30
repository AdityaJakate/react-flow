package com.eqomply.rbisimplify.golden;

import com.eqomply.rbisimplify.golden.GoldenFile.GoldDuty;
import com.eqomply.rbisimplify.golden.GoldenFile.NotDuty;
import com.eqomply.rbisimplify.golden.GoldenScorer.StoredDuty;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GoldenScorerTest {
    static final String REPORT = "Banks shall report frauds to the Reserve Bank within 14 days from the date of classification.";
    static final String POLICY = "Banks shall have a Board-approved policy on fraud risk management.";
    static final String REVIEW = "The policy shall be reviewed by the Board at least once in three years.";
    static final String POWER = "The Reserve Bank may call for any information from the bank.";
    static final String PARA_5 = POLICY + " " + REVIEW;

    static GoldDuty gold(String id, String para, String sentence, String mustDo, String due) {
        return new GoldDuty(id, "II", para, null, sentence, mustDo, "entity", due, "process", List.of(), List.of("shall"), "normal");
    }

    static GoldenFile file(boolean complete, List<GoldDuty> duties, List<NotDuty> notDuties) {
        return new GoldenFile("md-1", "Fraud Directions", null, "2026-12-28", "Compliance expert agent (AI), not a person", complete,
                complete ? List.of() : List.of("Chapter IV"), duties, notDuties, null);
    }

    static StoredDuty stored(String code, String para, String title, String plain, String quote, String sentence, String due) {
        return new StoredDuty(code, para, title, plain, quote, sentence, due);
    }

    @Test
    void pairsByQuoteThenSentenceThenParagraphAndScoresEachMeasure() {
        GoldenFile f = file(true, List.of(
                gold("g1", "5", POLICY, "Have a Board-approved fraud risk policy", null),
                gold("g2", "5", REVIEW, "Review the fraud policy every three years", "at least once in three years"),
                gold("g3", "8", REPORT, "Report frauds to RBI within 14 days", "within 14 days from the date of classification"),
                gold("g4", "9", "Banks shall keep records of frauds for ten years.", "Keep fraud records for ten years", null)), List.of());
        List<StoredDuty> register = List.of(
                // Quote holds both of paragraph 5's sentences; the title says which.
                stored("ai-1", "5", "Review the fraud policy every three years", "The Board must review the fraud policy at least every three years.",
                        PARA_5, PARA_5, "At least once in three years"),
                stored("ai-2", "5", "Have a Board-approved fraud risk policy", "Banks must have a fraud policy the Board approved.",
                        PARA_5, POLICY, null),
                // Its exact sentence, citing the wrong paragraph.
                stored("ai-3", "7", "Report frauds to RBI within 14 days", "Banks must report frauds within 14 days.", REPORT, REPORT, "within 14 days"),
                // Not a duty in the set at all.
                stored("ai-4", "12", "Train staff on frauds", "Banks must train staff.", "Banks shall train staff.", "Banks shall train staff.", null));
        GoldenScorer.Result r = GoldenScorer.score(List.of(f), Map.of("md-1", "Fraud Directions"), Map.of("md-1", register));

        GoldenScorer.DocumentScore d = r.documents().get(0);
        assertEquals(3, d.matched());
        assertEquals(List.of("g4"), d.goldMissed());
        assertEquals(List.of("ai-4"), d.storedUnmatched());
        Map<String, String> pairs = new java.util.HashMap<>();
        d.pairs().forEach(p -> pairs.put(p.gold(), p.stored()));
        assertEquals(Map.of("g1", "ai-2", "g2", "ai-1", "g3", "ai-3"), pairs, "each gold duty pairs with the closest duty, once");
        GoldenScorer.Scores s = r.overall();
        assertEquals(75.0, s.recall());
        assertEquals(75.0, s.precision());
        assertEquals(66.7, s.citationAccuracy(), "ai-3 cites 7, not 8");
        assertEquals(66.7, s.spanExact(), "ai-1 quotes the whole paragraph, not the sentence");
        assertEquals(50.0, s.dueAgreement(), "ai-1's due holds the gold due; ai-3's due leaves part out");
        assertNotNull(s.meaningKept());
        assertEquals(r.overall(), r.overallComplete());
        assertTrue(r.labelledByAi());
    }

    @Test
    void aDutyWhoseSentenceIsMarkedNotADutyIsWrong() {
        GoldenFile f = file(false, List.of(gold("g1", "5", POLICY, "Have a fraud policy", null)),
                List.of(new NotDuty("II", "6", POWER, "RBI's own power")));
        List<StoredDuty> register = List.of(
                stored("ai-1", "5", "Have a fraud policy", "Banks must have a fraud policy.", POLICY, POLICY, null),
                stored("ai-2", "6", "Give RBI information it asks for", "RBI may ask for information.", POWER, POWER, null));
        GoldenScorer.Result r = GoldenScorer.score(List.of(f), Map.of("md-1", "t"), Map.of("md-1", register));
        GoldenScorer.DocumentScore d = r.documents().get(0);
        assertEquals(List.of("ai-2"), d.storedNotDuty());
        assertEquals(1, d.counts().storedNotDuty());
        assertEquals(50.0, r.overall().precision());
        assertFalse(d.complete());
        assertEquals(List.of("Chapter IV"), d.gaps());
        assertNull(r.overallComplete().recall(), "an incomplete file is left out of the complete-only scores");
    }

    @Test
    void sharedWordsPairWhenTheQuoteIsWordedDifferently() {
        GoldenFile f = file(true, List.of(gold("g1", "8", REPORT, "Report frauds within 14 days", null)), List.of());
        String close = "Banks shall report frauds to the Reserve Bank within 14 days from the date of their classification.";
        GoldenScorer.Result r = GoldenScorer.score(List.of(f), Map.of("md-1", "t"),
                Map.of("md-1", List.of(stored("ai-1", "8", "Something else", "Unrelated.", close, close, null))));
        assertEquals("same sentence", r.documents().get(0).pairs().get(0).how());
        assertEquals(0.0, r.overall().spanExact());
    }

    @Test
    void samePararaphAndCloseWordsPairWhenTheQuoteIsElsewhere() {
        GoldenFile f = file(true, List.of(gold("g1", "8", REPORT, "Report frauds to RBI within 14 days", null)), List.of());
        StoredDuty s = stored("ai-1", "8", "Report frauds to RBI within 14 days", "Banks must report frauds to the Reserve Bank within 14 days.",
                null, null, null);
        GoldenScorer.Result r = GoldenScorer.score(List.of(f), Map.of("md-1", "t"), Map.of("md-1", List.of(s)));
        assertEquals("same paragraph", r.documents().get(0).pairs().get(0).how());
        StoredDuty other = new StoredDuty("ai-1", "9", s.title(), s.plain(), null, null, null);
        assertEquals(0, GoldenScorer.score(List.of(f), Map.of("md-1", "t"), Map.of("md-1", List.of(other))).documents().get(0).matched(),
                "another paragraph doesn't pair on words alone");
    }

    @Test
    void documentsNotInTheRegisterAreListedAndNotScored() {
        GoldenFile f = file(true, List.of(gold("g1", "8", REPORT, "Report", null)), List.of());
        GoldenScorer.Result r = GoldenScorer.score(List.of(f), Map.of(), Map.of());
        assertTrue(r.documents().isEmpty());
        assertEquals(List.of("md-1"), r.documentsNotInRegister());
        assertNull(r.overall().recall(), "nothing to count");
        assertNull(r.overall().precision());
    }

    @Test
    void anEmptyRegisterScoresZeroRecallAndNoPrecision() {
        GoldenFile f = file(true, List.of(gold("g1", "8", REPORT, "Report", null)), List.of());
        GoldenScorer.Result r = GoldenScorer.score(List.of(f), Map.of("md-1", "t"), Map.of());
        assertEquals(0.0, r.overall().recall());
        assertNull(r.overall().precision());
        assertEquals(1, r.documents().get(0).goldDuties());
        assertEquals(0, r.documents().get(0).storedDuties());
    }

    @Test
    void fragmentsAreCounted() {
        GoldenFile f = file(true, List.of(gold("g1", "8", "Banks shall report frauds ... within 14 days", "Report", null)), List.of());
        GoldenScorer.Result r = GoldenScorer.score(List.of(f), Map.of("md-1", "t"),
                Map.of("md-1", List.of(stored("ai-1", "8", "Report frauds", "x", REPORT, REPORT, null))));
        assertEquals(1, r.documents().get(0).fragments());
        assertEquals(1, r.documents().get(0).matched(), "every piece is in the quote, in order");
    }

    @Test
    void theCheckerCatchRateCountsGoldMismatchesTheRulesMissed() {
        GoldenFile f = file(true, List.of(
                gold("g1", "5", POLICY, "Have a Board-approved fraud risk policy", null),
                gold("g3", "8", REPORT, "Report frauds to RBI within 14 days", null)), List.of(new NotDuty("II", "6", POWER, "RBI's own power")));
        List<StoredDuty> register = List.of(
                // Cites the wrong paragraph: a mismatch the rules didn't flag; the checker doubted it.
                new StoredDuty("ai-1", "7", "Have a Board-approved fraud policy", "Have one.", POLICY, POLICY, null, false, "partly"),
                // A labelled non-duty the rules didn't flag; the checker said it supports it.
                new StoredDuty("ai-2", "6", "Give RBI information", "RBI may ask.", POWER, POWER, null, false, "supports"),
                // A mismatch the rules flagged themselves: not counted.
                new StoredDuty("ai-3", "9", "Report frauds within 14 days", "Report.", REPORT, REPORT, null, true, null));
        GoldenScorer.Result r = GoldenScorer.score(List.of(f), java.util.Map.of("md-1", "Fraud Directions"), java.util.Map.of("md-1", register));
        GoldenScorer.CheckerScore c = r.checker();
        assertEquals(2, c.rulesMissed());
        assertEquals(2, c.checkedByChecker());
        assertEquals(1, c.checkerFlagged());
        assertEquals(50.0, c.catchRate());
        assertEquals(Boolean.TRUE, c.kept(), "at least 30%");

        GoldenScorer.Result none = GoldenScorer.score(List.of(f), java.util.Map.of("md-1", "Fraud Directions"), java.util.Map.of("md-1", List.of(
                new StoredDuty("ai-1", "7", "Have a Board-approved fraud policy", "Have one.", POLICY, POLICY, null))));
        assertNull(none.checker().catchRate(), "no checker answers: no rate");
        assertNull(none.checker().kept());
    }

    @Test
    void clauseAccuracyIsAMeasureOfItsOwnBesideParagraphCitations() {
        GoldDuty withClause = new GoldDuty("g1", "II", "5", "(2)(a)", POLICY, "Have a Board-approved fraud risk policy", "entity", null,
                "policy", List.of(), List.of("shall"), "normal");
        GoldDuty other = new GoldDuty("g2", "II", "5", "(3)", REVIEW, "Review the fraud policy every three years", "entity", null,
                "process", List.of(), List.of("shall"), "normal");
        GoldDuty noClause = gold("g3", "8", REPORT, "Report frauds to RBI within 14 days", null);
        GoldenFile f = file(true, List.of(withClause, other, noClause), List.of());
        List<StoredDuty> register = List.of(
                new StoredDuty("ai-1", "5", "Have a Board-approved fraud risk policy", "Have one.", POLICY, POLICY, null, false, null, "(2)(a)"),
                new StoredDuty("ai-2", "5", "Review the fraud policy every three years", "Review it.", REVIEW, REVIEW, null, false, null, null),
                new StoredDuty("ai-3", "8", "Report frauds to RBI within 14 days", "Report.", REPORT, REPORT, null, false, null, "(1)"));
        GoldenScorer.Scores s = GoldenScorer.score(List.of(f), Map.of("md-1", "t"), Map.of("md-1", register)).overall();
        assertEquals(100.0, s.citationAccuracy(), "every pair cites the right paragraph");
        assertEquals(50.0, s.clauseAccuracy(), "of the two gold duties naming a clause, ai-2 names none");
        assertTrue(s.byName().containsKey("clauseAccuracy"));
    }
}
