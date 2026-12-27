package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.eqomply.rbisimplify.obligation.QuoteVerifier.Result.*;
import static org.junit.jupiter.api.Assertions.*;

class QuoteVerifierTest {
    static final String PARA_6 = "6. NBFCs shall communicate, not later than one month from the occurrence of any change in the complete "
            + "postal address, telephone number/s and fax number/s of the registered/ corporate office to the Regional Office.";

    @Test
    void anExactQuoteIsVerified() {
        assertEquals(VERIFIED, QuoteVerifier.verify(PARA_6, List.of(PARA_6)));
    }

    @Test
    void spacingAndCurlyQuotesDoNotMatter() {
        String text = "An NBFC shall constitute a Risk Management Committee (RMC) either at the Board or executive level.";
        assertEquals(VERIFIED, QuoteVerifier.verify("\u201cAn NBFC shall constitute a Risk  Management\nCommittee (RMC)\u201d", List.of(text)));
    }

    @Test
    void ellipsesAtTheEndsAndInsideAreAllowed() {
        String text = "The NBFC shall carry out periodic review of risk categorisation of accounts, with such periodicity being at "
                + "least once in every six months, and the need for applying enhanced due diligence measures.";
        assertEquals(VERIFIED, QuoteVerifier.verify("\"…periodic review of risk categorisation of accounts, with such periodicity being at least once in every six months…\"", List.of(text)));
        assertEquals(VERIFIED, QuoteVerifier.verify("periodic review of risk categorisation … at least once in every six months", List.of(text)));
        assertEquals(NOT_FOUND, QuoteVerifier.verify("at least once in every six months … periodic review", List.of(text)), "pieces must be in order");
        assertEquals(NOT_FOUND, QuoteVerifier.verify("The NBFC shall … not", List.of(text)), "a short piece must be found too");
    }

    @Test
    void theAiShorteningMarkIsDropped() {
        String cut = PARA_6.substring(0, 80) + " …";
        assertEquals(VERIFIED, QuoteVerifier.verify(cut, List.of(PARA_6)));
    }

    @Test
    void aParagraphNumberInFrontMayBeMissingFromTheStoredText() {
        assertEquals(VERIFIED, QuoteVerifier.verify("6. NBFCs shall communicate, not later than one month", List.of(PARA_6.substring(3))));
    }

    @Test
    void wordsTheTextDoesNotHaveAreNotFound() {
        assertEquals(NOT_FOUND, QuoteVerifier.verify("In short: paragraph 53 asks for robust software that generates alerts.", List.of(PARA_6)));
        assertEquals(NOT_FOUND, QuoteVerifier.verify("NBFCs shall communicate within two months", List.of(PARA_6)));
    }

    @Test
    void severalParagraphsAreReadTogether() {
        assertEquals(VERIFIED, QuoteVerifier.verify("Regional Office. The second", List.of(PARA_6, "The second paragraph.")));
    }

    @Test
    void nothingToCheck() {
        assertEquals(NO_QUOTE, QuoteVerifier.verify("  ", List.of(PARA_6)));
        assertEquals(NO_QUOTE, QuoteVerifier.verify(null, List.of(PARA_6)));
        assertEquals(NO_SOURCE, QuoteVerifier.verify(PARA_6, List.of()));
    }

    @Test
    void aShortWordingMayDifferInLetterCaseOnly() {
        String text = "Banks shall report the incident within 14 days from the date of detection.";
        assertEquals(NOT_FOUND, QuoteVerifier.verify("Within 14 days from the date of detection", List.of(text)));
        assertEquals(VERIFIED, QuoteVerifier.verifyIgnoringCase("Within 14 days from the date of detection", List.of(text)));
        assertEquals(NOT_FOUND, QuoteVerifier.verifyIgnoringCase("within 7 days", List.of(text)));
        assertEquals(NO_SOURCE, QuoteVerifier.verifyIgnoringCase("within 14 days", null));
    }
}
