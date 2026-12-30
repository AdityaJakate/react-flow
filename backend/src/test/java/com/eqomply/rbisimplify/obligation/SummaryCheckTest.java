package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SummaryCheckTest {
    final ParagraphIndex text = new ParagraphIndex(List.of(
            new ParagraphIndex.Para("3", "c1", "Chapter I", "These Directions shall come into force from April 1, 2027."),
            new ParagraphIndex.Para("8", "c2", "Chapter II", "Banks shall report frauds of Rs. 1 crore and above within 14 days.")), null);

    @Test
    void everySentenceCitedAndMatchingPasses() {
        SummaryCheck c = SummaryCheck.of(List.of("The rules apply from 1 April 2027.", "Frauds of ₹1 crore or more go to RBI in 14 days."),
                List.of(List.of("3"), List.of("8")), text);
        assertEquals("AUTO_CHECKED", c.label());
        assertTrue(c.sentences().stream().allMatch(s -> Boolean.TRUE.equals(s.factsMatch())));
    }

    @Test
    void aSentenceWithNoCitationOrAWrongFigureKeepsItAnAiDraft() {
        SummaryCheck wrong = SummaryCheck.of(List.of("The rules apply from 1 April 2028."), List.of(List.of("3")), text);
        assertEquals("AI_UNCHECKED", wrong.label());
        assertEquals(List.of("Not in RBI's text: 1 April 2028"), wrong.sentences().get(0).problems());

        SummaryCheck uncited = SummaryCheck.of(List.of("The rules apply from 1 April 2027.", "Banks report frauds."),
                List.of(List.of("3")), text);
        assertEquals("AI_UNCHECKED", uncited.label(), "an older summary has no citations at all");
        assertEquals(List.of(SummaryCheck.NO_CITATION), uncited.sentences().get(1).problems());

        SummaryCheck noText = SummaryCheck.of(List.of("Applies from 1 April 2027."), List.of(List.of("3")), ParagraphIndex.EMPTY);
        assertNull(noText.sentences().get(0).factsMatch());
        assertEquals("AI_UNCHECKED", noText.label());
    }
}
