package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** C2: which sentences set duties, and which a duty covers. */
class DutySentenceScannerTest {

    @Test
    void dutyWordsMakeADutySentenceButNamingStartingDefiningAndAmendingDoNot() {
        for (String s : List.of("Banks shall report frauds within 14 days.", "An NBFC should have a policy.",
                "The bank must keep records.", "Every RE is required to appoint a Principal Officer.",
                "Banks are advised to review their limits.", "No NBFC shall accept deposits.", "The bank shall ensure that the KYC is updated.",
                "Banks shall put in place a Board-approved policy.", "Banks are directed to stop the scheme."))
            assertTrue(DutySentenceScanner.dutySentence(s), s);
        for (String s : List.of("These Directions shall be called the Fraud Directions, 2026.",
                "These Directions shall come into force on April 1, 2027.", "'Bank' shall mean a banking company.",
                "Words used shall have the same meaning as in the Act.", "Paragraph 4 shall stand deleted.",
                "The following shall be substituted for paragraph 5.", "These Directions shall apply to all NBFCs.",
                "The Reserve Bank may call for information.", "Banks report frauds online."))
            assertFalse(DutySentenceScanner.dutySentence(s), s);
    }

    @Test
    void definitionsAreNotDutySentencesButWhatAPolicyMustIncludeIs() {
        for (String s : List.of("'Customer' shall include a person who is a beneficiary of transactions.",
                "(iii) \u201cGroup\u201d shall include the parent and its subsidiaries.",
                "The term 'deposit' shall include money received by way of an advance.",
                "In these Directions, unless the context otherwise requires, the terms herein shall bear the meanings assigned to them below.",
                "'Principal Officer' means an officer who is required to furnish information to the FIU-IND."))
            assertFalse(DutySentenceScanner.dutySentence(s), s);
        for (String s : List.of("The policy shall include the criteria for identifying fraud.",
                "The Board-approved policy shall also include a review every year.",
                "Banks must ensure that the fair practices code includes the grievance redressal mechanism."))
            assertTrue(DutySentenceScanner.dutySentence(s), s);
    }

    @Test
    void aSentenceIsCoveredByAQuoteOverItOrByADutyOnTheSameParagraphHoldingHalfItsWords() {
        String p5 = "Banks shall report every fraud to the Reserve Bank within 14 days of detection. "
                + "Banks shall also keep records of each fraud for ten years. "
                + "Banks shall train their staff on fraud risks every year.";
        int start = p5.indexOf("Banks shall report"), end = p5.indexOf("detection.") + "detection.".length();
        var placed = new DutySentenceScanner.Duty("ai-1", Set.of("5"), "5", start, end, Obligation.ANCHOR_PARAGRAPH,
                "Report frauds to RBI within 14 days", null);
        var words = new DutySentenceScanner.Duty("ai-2", Set.of("5"), null, null, null, null,
                "Keep records of each fraud", "Keep fraud records for ten years.");
        var elsewhere = new DutySentenceScanner.Duty("ai-3", Set.of("6"), null, null, null, null,
                "Train staff on fraud risks every year", "Train the staff every year on fraud risks.");
        var found = DutySentenceScanner.scan(List.of(new DutySentenceScanner.Source("5", "Para 5", DutySentenceScanner.SOURCE_PARAGRAPH, p5, null)),
                List.of(placed, words, elsewhere));
        assertEquals(3, found.size());
        assertEquals("ai-1", found.get(0).coveredBy(), "the quote overlaps it");
        assertEquals("ai-2", found.get(1).coveredBy(), "same paragraph, enough of its words");
        assertNull(found.get(2).coveredBy(), "a duty on another paragraph doesn't cover it");
        assertTrue(found.get(2).possiblyMissed());
        assertEquals(p5.substring(found.get(2).start(), found.get(2).end()), found.get(2).sentence());
        assertEquals(64, found.get(2).sha().length());
    }

    @Test
    void anotherBearersSentenceIsNeverAPossibleMissedDuty() {
        String p = "The Reserve Bank shall publish the list of defaulters. The borrower shall submit stock statements monthly.";
        var found = DutySentenceScanner.scan(List.of(new DutySentenceScanner.Source("2", "Para 2", DutySentenceScanner.SOURCE_PARAGRAPH, p, null)), List.of());
        assertEquals(List.of("rbi", "customer"), found.stream().map(DutySentenceScanner.Found::bearer).toList());
        assertTrue(found.stream().noneMatch(DutySentenceScanner.Found::possiblyMissed));
    }

    @Test
    void aStoredQuoteIsReadWhenRbisTextIsNotStoredAndASentenceIsListedOncePerParagraph() {
        String quote = "Banks shall appoint a nodal officer. Banks shall display the officer's name on the website.";
        int end = quote.indexOf('.') + 1;
        var owner = new DutySentenceScanner.Duty("ai-7", Set.of("8"), null, 0, end, Obligation.ANCHOR_STORED_QUOTE, "Appoint a nodal officer", null);
        var src = new DutySentenceScanner.Source("8", null, DutySentenceScanner.SOURCE_STORED_QUOTE, quote, "ai-7");
        var found = DutySentenceScanner.scan(List.of(src, src), List.of(owner));
        assertEquals(2, found.size(), "the same quote twice gives each sentence once");
        assertEquals("ai-7", found.get(0).coveredBy());
        assertNull(found.get(1).coveredBy());
        assertEquals(0.0, DutySentenceScanner.share("", "x", "y"));
        assertTrue(DutySentenceScanner.share("Banks shall keep records of frauds.", "Keep records of frauds", null) >= 0.5);
    }
}
