package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.golden.GoldenScorerClauseProbe;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Citations to a clause resolve to the paragraph plus that clause's span, and the address names the clause only as the
 * paragraph's text has it. TEST DATA: the paragraph texts were written for this test in RBI's style.
 */
class ClauseAddressTest {
    static final String FIVE = "(1) Every NBFC shall have a Board approved fraud policy.\n(2) The NBFC shall:\n"
            + "(a) report every fraud of ₹1 lakh or more to RBI within 14 days;\n(b) report frauds below ₹1 lakh every quarter.\n"
            + "Provided that a fraud involving a staff member shall be reported within 7 days.";
    static final String SEVEN = "The NBFC shall keep a record of every fraud reported.\nExplanation 1: A record includes an electronic record.";
    static final ParagraphIndex INDEX = new ParagraphIndex(List.of(
            new ParagraphIndex.Para("5", "c2", "Chapter II: Frauds", FIVE),
            new ParagraphIndex.Para("7", "c2", "Chapter II: Frauds", SEVEN)), null);

    private static QuoteAnchor.Anchor anchor(String citation, String title, String aiQuote) {
        return QuoteAnchor.anchor(List.of(INDEX), citation, null, aiQuote, title, null);
    }

    @Test
    void theCitationsClauseResolvesToItsSpan() {
        QuoteAnchor.Anchor a = anchor("5(2)(b)", "Report frauds below ₹1 lakh every quarter", null);
        assertEquals(QuoteAnchor.Outcome.PARAGRAPH, a.outcome());
        assertEquals("Para 5(2)(b)", a.address());
        assertEquals("(2)(b)", a.clause().label());
        assertEquals("(b) report frauds below ₹1 lakh every quarter.", a.clause().in(FIVE));
        assertTrue(a.clause().contains(a.span().start(), a.span().start() + 1), "the quoted sentence starts in the clause");
        assertTrue(a.quote().endsWith("within 7 days."), "the quote carries the proviso after it, as before; the clause is still (2)(b)");
        assertEquals("5", a.quotePara(), "the quote's paragraph label has no clause: QuoteSpan offsets stay paragraph offsets");
    }

    @Test
    void theSentenceIsPickedFromTheCitedClause() {
        // The title fits clause (a) better, but the citation names (b): the quote comes from (b).
        QuoteAnchor.Anchor a = anchor("5(2)(b)", "Report every fraud to RBI", null);
        assertTrue(a.quote().contains("below ₹1 lakh"), a.quote());
        assertEquals("Para 5(2)(b)", a.address());
    }

    @Test
    void withoutAClauseTheQuotesInnermostClauseIsTheAddress() {
        QuoteAnchor.Anchor a = anchor("5", "Report every fraud of ₹1 lakh or more within 14 days", "report every fraud of ₹1 lakh or more to RBI within 14 days");
        assertEquals("Para 5(2)(a)", a.address());
        assertEquals("(2)(a)", a.clause().label());
    }

    @Test
    void aClauseTheTextDoesNotHaveIsNeverInTheAddress() {
        QuoteAnchor.Anchor a = anchor("5(9)", "Have a Board approved fraud policy", null);
        assertEquals(QuoteAnchor.Outcome.PARAGRAPH, a.outcome());
        assertEquals("Para 5(1)", a.address(), "(9) isn't in paragraph 5, so the address names where the quote is");
    }

    @Test
    void provisosAndExplanationsAreAddressed() {
        QuoteAnchor.Anchor p = anchor("5 proviso", "Report staff frauds within 7 days", null);
        assertEquals("Para 5 proviso", p.address());
        assertTrue(p.quote().startsWith("Provided that"));
        ParagraphIndex.Resolution r = INDEX.resolve("7 Explanation 1");
        assertEquals(ParagraphIndex.Status.FOUND, r.status());
        assertEquals("explanation 1", r.clause());
        assertEquals("(2)(b)", INDEX.resolve("Para 5(2)(b)").clause());
        assertNull(INDEX.resolve("5").clause());
    }

    @Test
    void aPlacedQuoteGetsItsClauseWhereItSits() {
        int start = FIVE.indexOf("report every fraud");
        QuoteSpan span = new QuoteSpan(start, FIVE.indexOf(";", start) + 1);
        QuoteAnchor.InPlace p = QuoteAnchor.inPlace(List.of(INDEX), "5", QuoteSpan.sha(FIVE), span);
        assertEquals("Para 5(2)(a)", p.address());
        assertEquals("(2)(a)", p.clause().label());
        assertNull(QuoteAnchor.inPlace(List.of(INDEX), "5", "0".repeat(64), span), "another text: nothing to say");
    }

    @Test
    void clauseAccuracyIsSeparateFromParagraphAccuracy() {
        assertNull(GoldenScorerClauseProbe.clauseRight(null, true, "(1)"), "no gold clause: not counted");
        assertNull(GoldenScorerClauseProbe.clauseRight("Note (1)", true, "(1)"), "notes are not clauses");
        assertTrue(GoldenScorerClauseProbe.clauseRight("(1)", true, "(1)(b)"), "a clause inside the gold clause");
        assertFalse(GoldenScorerClauseProbe.clauseRight("(1)", true, "(10)"));
        assertFalse(GoldenScorerClauseProbe.clauseRight("(1)", true, null), "the paragraph alone isn't the clause");
        assertFalse(GoldenScorerClauseProbe.clauseRight("(1)", false, "(1)"), "the wrong paragraph");
        assertTrue(GoldenScorerClauseProbe.clauseRight("Proviso", true, "proviso"));
    }
}
