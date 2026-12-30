package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class QuoteSpanTest {
    static final String BODY = "The REs shall  ensure that the \u201cKey Facts Statement\u201d is given\nto the borrower \u2013 in a language understood by the borrower.";

    @Test
    void findsAQuoteDespiteSpacingQuoteMarksAndDashes() {
        QuoteSpan s = QuoteSpan.find(BODY, "the \"Key Facts Statement\" is given to the borrower - in a language");
        assertNotNull(s);
        assertEquals("the \u201cKey Facts Statement\u201d is given\nto the borrower \u2013 in a language", s.in(BODY), "the span is RBI's text as stored");
        assertEquals(new QuoteSpan(0, 13), QuoteSpan.find(BODY, "\"The REs shall  \""), "edge quote marks and spaces are not RBI's");
    }

    @Test
    void aQuoteNotThereOrWithAGapIsNotOneSpan() {
        assertNull(QuoteSpan.find(BODY, "The REs may ensure"));
        assertNull(QuoteSpan.find(BODY, "The REs shall … the borrower"));
        assertNull(QuoteSpan.find(null, "x"));
    }

    @Test
    void theFingerprintChangesWithTheText() {
        assertEquals(64, QuoteSpan.sha(BODY).length());
        assertEquals(QuoteSpan.sha(BODY), QuoteSpan.sha(new String(BODY)));
        assertNotEquals(QuoteSpan.sha(BODY), QuoteSpan.sha(BODY + " "));
        assertThrows(IllegalArgumentException.class, () -> new QuoteSpan(5, 2));
    }
}
