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
}
