package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class QuoteAnchorTest {
    static final String CH1_2 = "These Directions shall apply to every NBFC registered with the Reserve Bank.";
    static final String CH4_2 = "An NBFC shall give the borrower a loan application form in a language understood by the borrower. "
            + "The form shall list the documents to be submitted with the application.";
    final ParagraphIndex text = new ParagraphIndex(List.of(
            new ParagraphIndex.Para("2", "c1", "Chapter I: Preliminary", CH1_2),
            new ParagraphIndex.Para("2", "c4", "Chapter IV: Fair Practices", CH4_2),
            new ParagraphIndex.Para("3", "c4", "Chapter IV: Fair Practices", "The NBFC shall acknowledge every application in writing.")), null);

    @Test
    void placesAFreshQuoteOnTheExactSentenceOfTheExactParagraph() {
        QuoteAnchor.Anchor a = QuoteAnchor.anchor(List.of(text), "IV/2", null, null, "List the documents on the application form",
                "The form must list the documents to submit.");
        assertEquals(QuoteAnchor.Outcome.PARAGRAPH, a.outcome());
        assertEquals("The form shall list the documents to be submitted with the application.", a.quote());
        assertEquals(a.quote(), CH4_2.substring(a.span().start(), a.span().end()));
        assertEquals("IV/2", a.quotePara());
        assertEquals("Ch IV, 2", a.address());
        assertEquals(QuoteSpan.sha(CH4_2), a.sha());
        assertEquals(QuoteVerifier.Result.VERIFIED, QuoteVerifier.verifySpan(a.quote(), a.span().start(), a.span().end(), a.sha(),
                text.sourcesFor(a.quotePara())));
    }

    @Test
    void aBareRepeatedNumberIsNeverGuessed() {
        assertEquals(QuoteAnchor.Outcome.AMBIGUOUS, QuoteAnchor.anchor(List.of(text), "2", null, null, "Give a loan application form", null).outcome());
    }

    @Test
    void reanchoringFollowsTheStoredQuoteToItsChapter() {
        // Stored before chapters were told apart: cites "2", quotes the whole of Chapter IV's paragraph 2.
        QuoteAnchor.Anchor a = QuoteAnchor.anchor(List.of(text), "2", CH4_2, null, "Give the borrower an application form in their language", null);
        assertEquals(QuoteAnchor.Outcome.PARAGRAPH, a.outcome());
        assertEquals("IV/2", a.quotePara());
        assertEquals("Ch IV, 2", a.address());
        assertEquals("An NBFC shall give the borrower a loan application form in a language understood by the borrower.", a.quote());

        QuoteAnchor.Anchor again = QuoteAnchor.anchor(List.of(text), "2", a.quote(), null, "Give the borrower an application form in their language", null);
        assertEquals(a.quote(), again.quote(), "running it again changes nothing");
        assertEquals(a.span(), again.span());

        assertEquals(QuoteAnchor.Outcome.AMBIGUOUS, QuoteAnchor.anchor(List.of(text), "2", "shall", null, "t", null).outcome(),
                "a stored quote found in both chapters can't decide");
        assertEquals(QuoteAnchor.Outcome.NOT_FOUND, QuoteAnchor.anchor(List.of(text), "2", "Words RBI never wrote.", null, "t", null).outcome());
        QuoteAnchor.Anchor moved = QuoteAnchor.anchor(List.of(text), "5", "The NBFC shall acknowledge every application in writing.", null, "t", null);
        assertEquals("3", moved.quotePara(), "a quote whose citation names nothing is found in the paragraph that holds it");
    }

    @Test
    void withNoParagraphTextTheStoredQuoteStandsInForTheParagraph() {
        String stored = "Amounts of investment in Central Government Securities shall be reckoned at face value. Any premium shall be amortised.";
        QuoteAnchor.Anchor a = QuoteAnchor.anchor(List.of(), "34, 35", stored, null, "Count investments at face value", "Use face value.");
        assertEquals(QuoteAnchor.Outcome.STORED_QUOTE, a.outcome());
        assertEquals(stored, a.quote(), "the stored quote is kept whole");
        assertEquals("Amounts of investment in Central Government Securities shall be reckoned at face value.", a.sentence());
        assertEquals("34", a.quotePara());
        assertEquals("Para 34", a.address());
        assertEquals(stored, a.source());
        assertEquals(QuoteAnchor.Outcome.NO_QUOTE, QuoteAnchor.anchor(List.of(ParagraphIndex.EMPTY), "34", null, null, "t", null).outcome());
    }

    @Test
    void aStoredQuoteCutAt1500CharactersIsStillFound() {
        // Before exact sentences, a long paragraph was stored cut short with " …" at the end.
        String cut = CH4_2.substring(0, CH4_2.indexOf(" The form")) + " …";
        QuoteAnchor.Anchor a = QuoteAnchor.anchor(List.of(text), "2", cut, null, "Give the borrower an application form in their language", null);
        assertEquals(QuoteAnchor.Outcome.PARAGRAPH, a.outcome());
        assertEquals("IV/2", a.quotePara());
        assertEquals("An NBFC shall give the borrower a loan application form in a language understood by the borrower.", a.quote());
        assertEquals("words … left out", QuoteAnchor.untruncated("words … left out"), "only a cut at the very end is undone");
    }
}
