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

    @Test
    void theSpanCheckNeedsTheExactTextAtTheExactPlaceOfTheSameParagraph() {
        String body = "Banks shall report frauds within 14 days. Provided that small frauds go in the quarterly return.";
        String quote = "Banks shall report frauds within 14 days.";
        String sha = QuoteSpan.sha(body);
        assertEquals(QuoteVerifier.Result.VERIFIED, QuoteVerifier.verifySpan(quote, 0, quote.length(), sha, List.of("Other.", body)));
        assertEquals(QuoteVerifier.Result.NOT_FOUND, QuoteVerifier.verifySpan(quote, 1, quote.length() + 1, sha, List.of(body)), "wrong place");
        assertEquals(QuoteVerifier.Result.NOT_FOUND, QuoteVerifier.verifySpan(quote, 0, quote.length(), sha, List.of(body + " Changed.")),
                "RBI's text changed since the offsets were taken");
        assertEquals(QuoteVerifier.Result.NOT_FOUND, QuoteVerifier.verifySpan(quote, null, null, null, List.of(body)), "never placed");
        assertEquals(QuoteVerifier.Result.NO_SOURCE, QuoteVerifier.verifySpan(quote, 0, 5, sha, List.of()));
        assertEquals(QuoteVerifier.Result.NO_QUOTE, QuoteVerifier.verifySpan(" ", 0, 5, sha, List.of(body)));
        assertEquals(QuoteVerifier.Result.VERIFIED, QuoteVerifier.verify("Banks shall report frauds", List.of(body)),
                "the older check still reads words anywhere in the cited text");
    }
}
