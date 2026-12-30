package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ParagraphIndexTest {
    final ParagraphIndex index = new ParagraphIndex(List.of(
            new ParagraphIndex.Para("12", "c1", "Chapter II - General", "Twelve."),
            new ParagraphIndex.Para("14", "c1", "Chapter II - General", "Fourteen."),
            new ParagraphIndex.Para("54", "c2", "Chapter IIIA - Conduct", "Fifty-four."),
            new ParagraphIndex.Para("53", "c2", "Chapter IIIA - Conduct", "In short: use robust software.")), "The preamble.");

    @Test
    void findsEachCitedParagraph() {
        assertEquals(List.of("Twelve.", "Fourteen."), index.sourcesFor("12, 14"));
        assertEquals(List.of("Twelve."), index.sourcesFor("Para 12."));
    }

    @Test
    void aSubClauseFallsBackToItsParagraph() {
        assertEquals(List.of("Fifty-four."), index.sourcesFor("54(2)"));
    }

    @Test
    void introIsThePreambleAndChIsAChapter() {
        assertEquals(List.of("The preamble."), index.sourcesFor("Intro"));
        assertEquals(List.of("Fifty-four."), index.sourcesFor("Ch IIIA"));
    }

    @Test
    void anEditorsSummaryIsNotRbiText() {
        assertTrue(index.sourcesFor("53").isEmpty());
        assertTrue(new ParagraphIndex(List.of(), "In short: a summary.").isEmpty());
    }

    /** A Direction that numbers paragraphs again in each chapter, as some RBI Directions do. */
    final ParagraphIndex chapters = new ParagraphIndex(List.of(
            new ParagraphIndex.Para("1", "c1", "Chapter I: Preliminary", "These Directions shall come into force at once."),
            new ParagraphIndex.Para("2", "c1", "Chapter I: Preliminary", "These Directions apply to all NBFCs."),
            new ParagraphIndex.Para("2", "c4", "Chapter IV: Fair Practices", "An NBFC shall give the borrower a loan application form."),
            new ParagraphIndex.Para("5.1", "c4", "Chapter IV: Fair Practices", "The NBFC shall convey the sanction in writing."),
            new ParagraphIndex.Para("12A", "c4", "Chapter IV: Fair Practices", "A new paragraph.")), null);

    @Test
    void aBareNumberUsedInTwoChaptersIsAmbiguous() {
        assertTrue(chapters.numbersRepeatAcrossChapters());
        assertEquals(ParagraphIndex.Status.AMBIGUOUS, chapters.resolve("2").status());
        assertEquals(2, chapters.resolve("2").paragraphs().size());
        assertNull(chapters.resolve("2").label());
        assertEquals(ParagraphIndex.Status.FOUND, chapters.resolve("1").status(), "a number used once needs no chapter");
        assertEquals("Para 1", chapters.resolve("1").address());
    }

    @Test
    void aChapterMakesItExactWhicheverWayItIsWritten() {
        for (String cited : List.of("IV/2", "iv-2", "Ch IV, 2", "Ch IV 2", "Chapter IV: 2", "IV 2")) {
            var r = chapters.resolveAll(cited);
            assertEquals(1, r.size(), cited);
            assertEquals(ParagraphIndex.Status.FOUND, r.get(0).status(), cited);
            assertEquals("An NBFC shall give the borrower a loan application form.", r.get(0).paragraphs().get(0).body(), cited);
            assertEquals("IV/2", r.get(0).label(), cited);
            assertEquals("Ch IV, 2", r.get(0).address(), cited);
        }
        assertEquals("Ch IV, 2(1)(b)", chapters.resolve("IV/2(1)(b)").address(), "the sub-clause stays in the address");
        assertEquals("These Directions apply to all NBFCs.", chapters.sourcesFor("I/2").get(0));
    }

    @Test
    void labelsNameTheChapterOnlyWhenTheNumberRepeats() {
        List<ParagraphIndex.Para> ps = chapters.paragraphs();
        assertEquals("1", chapters.label(ps.get(0)));
        assertEquals("I/2", chapters.label(ps.get(1)));
        assertEquals("IV/2", chapters.label(ps.get(2)));
        assertEquals("5.1", chapters.label(ps.get(3)));
        assertEquals("Para 5.1(ii)", chapters.resolve("5.1(ii)").address());
        assertEquals("Para 12A", chapters.resolve("12A").address());
        assertFalse(index.numbersRepeatAcrossChapters());
    }

    @Test
    void aDottedNumberFallsBackToTheWholeNumberAnOlderReadingStored() {
        ParagraphIndex old = new ParagraphIndex(List.of(new ParagraphIndex.Para("5", "c1", "Text", "1 The NBFC shall convey the sanction.")), null);
        assertEquals(ParagraphIndex.Status.FOUND, old.resolve("5.1").status());
        assertEquals(ParagraphIndex.Status.NOT_FOUND, old.resolve("6.1").status());
        assertEquals(ParagraphIndex.Status.NOT_FOUND, chapters.resolve("99").status());
    }

    @Test
    void aWholeChapterAndAParagraphStayTwoPartsWhenTheyAreNotOneAddress() {
        var r = index.resolveAll("Ch IIIA, 12");
        assertEquals(List.of(ParagraphIndex.Status.CHAPTER, ParagraphIndex.Status.FOUND), r.stream().map(ParagraphIndex.Resolution::status).toList());
        assertEquals(List.of("Fifty-four.", "Twelve."), index.sourcesFor("Ch IIIA, 12"));
    }

    /** Every label the prompt shows must resolve to that one paragraph, whatever the chapter is called. */
    @Test
    void everyLabelResolvesBackToItsOwnParagraph() {
        ParagraphIndex mixed = new ParagraphIndex(List.of(
                new ParagraphIndex.Para("1", "c1", "Opening text", "Opening one."),
                new ParagraphIndex.Para("2", "c1", "Opening text", "Opening two."),
                new ParagraphIndex.Para("1", "c2", "Chapter 4: Scope", "Chapter four one."),
                new ParagraphIndex.Para("2", "c2", "Chapter 4: Scope", "Chapter four two."),
                new ParagraphIndex.Para("2", "c3", "Chapter IV - Duties", "Chapter IV two.")), null);
        for (ParagraphIndex.Para p : mixed.paragraphs()) {
            String label = mixed.label(p);
            ParagraphIndex.Resolution r = mixed.resolve(label);
            assertEquals(ParagraphIndex.Status.FOUND, r.status(), label);
            assertEquals(List.of(p), r.paragraphs(), label);
            assertEquals(label, r.label());
        }
        assertEquals("c1/2", mixed.label(mixed.paragraphs().get(1)));
        assertEquals("4/2", mixed.label(mixed.paragraphs().get(3)));
        assertEquals(ParagraphIndex.Status.AMBIGUOUS, mixed.resolve("2").status());
    }
}
