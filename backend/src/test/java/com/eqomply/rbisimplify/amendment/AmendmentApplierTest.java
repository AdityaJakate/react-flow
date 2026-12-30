package com.eqomply.rbisimplify.amendment;

import com.eqomply.rbisimplify.amendment.AmendmentApplier.*;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Applying operations to a parent's text. TEST DATA: the parent's paragraphs and the amendment sentences were written
 * for these tests in RBI's style; none is quoted from a real RBI document.
 */
class AmendmentApplierTest {
    static final LocalDate ON = LocalDate.of(2026, 6, 1);

    static final String P52 = "Every NBFC shall report a fraud to the Reserve Bank within fifteen days of its detection:\n"
            + "(a) to the Department of Supervision;\n"
            + "(b) to its Board within one month; and\n"
            + "(c) to the police where the amount exceeds Rs. 1 crore.\n"
            + "Provided that a Base Layer NBFC may report quarterly.\n"
            + "Provided further that nil reports are not needed.";

    static Text text(boolean readAfter) {
        return new Text("Fraud Directions (TEST DATA)", ON, List.of(
                new Para("c1/1", "c1", "Chapter I", 0, "1", null, "These Directions shall be called the Fraud Directions.", 0),
                new Para("c2/5.2", "c2", "Chapter II", 1, "5.2", null, P52, 0),
                new Para("c2/8", "c2", "Chapter II", 1, "8", null, "Every NBFC shall train its staff every year.", 1),
                new Para("c2/9", "c2", "Chapter II", 1, "9", null, "Every NBFC shall keep a log of frauds.", 2)), readAfter);
    }

    static Outcome apply(String amendment) {
        return apply(text(false), amendment);
    }

    static Outcome apply(Text t, String amendment) {
        Map<Integer, AmendmentOperation> ops = new LinkedHashMap<>();
        List<AmendmentOperation> parsed = AmendmentGrammar.parse(amendment);
        for (int i = 0; i < parsed.size(); i++) ops.put(i, parsed.get(i));
        return AmendmentApplier.apply(t, ops);
    }

    @Test
    void substitutesWordsEverywhereInTheParagraph() {
        Outcome o = apply("In paragraph 5.2, for the words “fifteen days”, the words “seven days” shall be substituted.");
        assertEquals(Status.APPLIED, o.results().get(0).status());
        assertTrue(o.changed().get("c2/5.2").startsWith("Every NBFC shall report a fraud to the Reserve Bank within seven days of"));
        assertEquals(Set.of("c2/5.2"), o.changed().keySet(), "nothing else changes");
    }

    @Test
    void wordsNotThereFailAndChangeNothing() {
        Outcome o = apply("In paragraph 5.2, for the words “thirty days”, the words “seven days” shall be substituted.");
        Result r = o.results().get(0);
        assertEquals(Status.FAILED, r.status());
        assertEquals("The words 'thirty days' are not in para 5.2 as it stood on 1 Jun 2026.", r.reason());
        assertTrue(o.changed().isEmpty());
    }

    @Test
    void newWordsAlreadyThereCountOnlyInTextReadAfterTheDay() {
        String a = "In paragraph 8, for the words “every two years”, the words “every year” shall be substituted.";
        Outcome read = apply(text(true), a);
        assertEquals(Status.ALREADY_IN_TEXT, read.results().get(0).status());
        assertTrue(read.changed().isEmpty());
        Outcome before = apply(text(false), a);
        assertEquals(Status.FAILED, before.results().get(0).status(), "the old words may simply be mistyped");
        assertTrue(before.results().get(0).reason().contains("The new words 'every year' are there"), before.results().get(0).reason());
    }

    @Test
    void aParagraphThatIsntThereFails() {
        Result r = apply("In paragraph 14, the words “every year” shall be deleted.").results().get(0);
        assertEquals(Status.FAILED, r.status());
        assertEquals("There is no para 14 in Fraud Directions (TEST DATA) as it stood on 1 Jun 2026.", r.reason());
    }

    @Test
    void changesAClauseOnly() {
        Outcome o = apply("In paragraph 5.2, in clause (b), for the words “one month”, the words “two weeks” shall be substituted.");
        assertTrue(o.changed().get("c2/5.2").contains("(b) to its Board within two weeks; and"));
        Outcome inA = apply("In paragraph 5.2, in clause (a), for the words “one month”, the words “two weeks” shall be substituted.");
        assertEquals(Status.FAILED, inA.results().get(0).status(), "the words are in clause (b), not (a)");
        assertEquals("The words 'one month' are not in para 5.2, clause (a) as it stood on 1 Jun 2026.", inA.results().get(0).reason());
    }

    @Test
    void substitutesAndDeletesAClause() {
        Outcome sub = apply("In paragraph 5.2, clause (c) shall be substituted by the following: “(c) to the police in every case.”");
        String body = sub.changed().get("c2/5.2");
        assertTrue(body.contains("(c) to the police in every case.\nProvided that"), body);
        assertFalse(body.contains("Rs. 1 crore"));
        Outcome del = apply("Clause (a) of paragraph 5.2 shall be deleted.");
        assertFalse(del.changed().get("c2/5.2").contains("Department of Supervision"));
        assertTrue(del.changed().get("c2/5.2").contains("(b) to its Board"));
    }

    @Test
    void provisos() {
        Outcome second = apply("In paragraph 5.2, the second proviso shall be omitted.");
        String body = second.changed().get("c2/5.2");
        assertTrue(body.endsWith("Provided that a Base Layer NBFC may report quarterly."), body);
        Outcome add = apply("In paragraph 8, the following proviso shall be added at the end, namely: “Provided that a new NBFC may start in its second year.”");
        assertEquals("Every NBFC shall train its staff every year.\nProvided that a new NBFC may start in its second year.", add.changed().get("c2/8"));
        Outcome none = apply("In paragraph 9, the proviso shall be deleted.");
        assertEquals(Status.FAILED, none.results().get(0).status());
        assertEquals("Para 9 has no proviso as it stood on 1 Jun 2026.", none.results().get(0).reason());
    }

    @Test
    void substitutesAWholeParagraphWithoutItsNumber() {
        Outcome o = apply("The existing paragraph 8 shall be substituted by the following: “8. Every NBFC shall train its staff twice a year.”");
        assertEquals("Every NBFC shall train its staff twice a year.", o.changed().get("c2/8"));
    }

    @Test
    void insertsAParagraphAfterAnother() {
        Outcome o = apply("After paragraph 8, the following paragraph 8A shall be inserted: “8A. Every NBFC shall test its fraud controls every year.”");
        assertEquals(1, o.inserted().size());
        Inserted i = o.inserted().get(0);
        assertEquals("c2/8", i.afterAddress());
        assertEquals("c2/8A", i.para().address());
        assertEquals("8A", i.para().no());
        assertEquals("Every NBFC shall test its fraud controls every year.", i.para().body());
        assertTrue(o.changed().isEmpty());
        Outcome again = apply(new Text("X", ON, List.of(text(false).paras().get(2),
                new Para("c2/8A", "c2", "Chapter II", 1, "8A", null, "Every NBFC shall test its fraud controls every year.", 2)), false),
                "After paragraph 8, the following paragraph 8A shall be inserted: “8A. Every NBFC shall test its fraud controls every year.”");
        assertEquals(Status.ALREADY_IN_TEXT, again.results().get(0).status());
    }

    @Test
    void aLaterOperationCanChangeAnInsertedParagraph() {
        Outcome o = apply("""
                (i) after paragraph 8, the following paragraph 8A shall be inserted: “8A. Every NBFC shall test its controls yearly.”
                (ii) in paragraph 8A, for the word “yearly”, the words “every six months” shall be substituted.
                """);
        assertEquals(List.of(Status.APPLIED, Status.APPLIED), o.results().stream().map(Result::status).toList());
        assertEquals("Every NBFC shall test its controls every six months.", o.inserted().get(0).para().body());
    }

    @Test
    void deletesAParagraph() {
        Outcome o = apply("Paragraph 9 shall be deleted.");
        assertEquals(List.of("c2/9"), o.deleted());
        Result missing = apply("Paragraph 19 shall be deleted.").results().get(0);
        assertEquals(Status.FAILED, missing.status());
        Result read = apply(text(true), "Paragraph 19 shall be deleted.").results().get(0);
        assertEquals(Status.ALREADY_IN_TEXT, read.status(), "RBI's text read after that day no longer has it");
    }

    @Test
    void oneFailureLeavesTheOthersStanding() {
        Outcome o = apply("""
                (a) in paragraph 8, for the words “every year”, the words “twice a year” shall be substituted;
                (b) in paragraph 8, for the words “its managers”, the words “its staff” shall be substituted;
                (c) paragraph 9 shall be deleted.
                """);
        assertEquals(List.of(Status.APPLIED, Status.FAILED, Status.APPLIED), o.results().stream().map(Result::status).toList());
        assertEquals("Every NBFC shall train its staff twice a year.", o.changed().get("c2/8"));
        assertEquals(List.of("c2/9"), o.deleted());
    }

    @Test
    void unreadInstructionsFail() {
        Result r = apply("Paragraphs 8 to 9 shall be renumbered as paragraphs 9 to 10.").results().get(0);
        assertEquals(Status.FAILED, r.status());
        assertTrue(r.reason().startsWith("We couldn't read this instruction, so nothing was changed:"));
    }

    @Test
    void ambiguousNumbersFail() {
        Text t = new Text("X", ON, List.of(
                new Para("c1/2", "c1", "Chapter I", 0, "2", null, "Text one shall apply.", 0),
                new Para("c2/2", "c2", "Chapter II", 1, "2", null, "Text two shall apply.", 0)), false);
        Result r = apply(t, "In paragraph 2, the word “shall” shall be deleted.").results().get(0);
        assertEquals(Status.FAILED, r.status());
        assertTrue(r.reason().contains("more than one chapter"), r.reason());
        Outcome chapter = apply(t, "In paragraph 2 of Chapter II, for the word “two”, the word “three” shall be substituted.");
        assertEquals("Text three shall apply.", chapter.changed().get("c2/2"));
    }

    @Test
    void clauseCitedInTheNumber() {
        Outcome o = apply("In paragraph 5.2(b), for the words “one month”, the words “two weeks” shall be substituted.");
        assertEquals(Status.APPLIED, o.results().get(0).status());
        assertTrue(o.changed().get("c2/5.2").contains("(b) to its Board within two weeks"));
    }
    // ---------- review fixes: whole words only, and no guessing between repeats ----------

    static Text figures() {
        return new Text("Return Directions (TEST DATA)", ON, List.of(
                new Para("c1/3", "c1", "Chapter I", 0, "3", null, "The return shall be filed within 15 days, and a nil return within 5 days. Staff often file late.", 0),
                new Para("c1/4", "c1", "Chapter I", 0, "4", null, "The Board shall review the returns. The Board shall record its review.", 1)), false);
    }

    @Test
    void oldWordsAreMatchedAsWholeWordsOnly() {
        Outcome o = apply(figures(), "In paragraph 3, for the figure “5”, the figure “7” shall be substituted.");
        assertEquals(Status.APPLIED, o.results().get(0).status());
        assertEquals("The return shall be filed within 15 days, and a nil return within 7 days. Staff often file late.", o.changed().get("c1/3"));
        Outcome inWord = apply(figures(), "In paragraph 3, for the word “ten”, the word “seven” shall be substituted.");
        assertEquals(Status.FAILED, inWord.results().get(0).status(), "'ten' is only inside 'often'");
        assertTrue(inWord.changed().isEmpty());
    }

    @Test
    void wordsThatStandTwiceNeedWhereverTheyOccur() {
        Outcome twice = apply(figures(), "In paragraph 4, for the words “The Board”, the words “The Audit Committee” shall be substituted.");
        assertEquals(Status.FAILED, twice.results().get(0).status());
        assertTrue(twice.results().get(0).reason().contains("more than once"), twice.results().get(0).reason());
        assertTrue(twice.changed().isEmpty());
        Outcome everywhere = apply(figures(),
                "In paragraph 4, for the words “The Board” wherever they occur, the words “The Audit Committee” shall be substituted.");
        assertEquals(Status.APPLIED, everywhere.results().get(0).status());
        assertEquals("The Audit Committee shall review the returns. The Audit Committee shall record its review.", everywhere.changed().get("c1/4"));
        Outcome insert = apply(figures(), "In paragraph 4, after the words “The Board”, the words “of Directors” shall be inserted.");
        assertEquals(Status.FAILED, insert.results().get(0).status(), "which of the two isn't said");
    }

    @Test
    void anAnnexParagraphNotInTheTextFailsInsteadOfChangingTheMainText() {
        Outcome o = apply("In paragraph 8 of Annex I, for the words “every year”, the words “every quarter” shall be substituted.");
        assertEquals(Status.FAILED, o.results().get(0).status());
        assertTrue(o.changed().isEmpty(), "para 8 of the main text is left alone");
    }
}
