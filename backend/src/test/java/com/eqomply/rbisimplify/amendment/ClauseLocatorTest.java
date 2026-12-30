package com.eqomply.rbisimplify.amendment;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** TEST DATA: the paragraph texts were written for these tests in RBI's style. */
class ClauseLocatorTest {
    static final String BODY = "An NBFC shall:\n(a) appoint an officer, who shall\n(i) report to the Board;\n(ii) meet the auditors;\n"
            + "(b) keep records, as per clause (a) above; and\n(c) file returns.\nProvided that this does not apply to Type I NBFCs.\n"
            + "Explanation 1: A record includes an electronic record.\nExplanation 2: A return means a statutory return.";

    private static String at(String part) {
        ClauseLocator.Span s = ClauseLocator.locate(BODY, part);
        return s == null ? null : BODY.substring(s.start(), s.end());
    }

    @Test
    void clausesRunToTheNextOfTheirSeries() {
        assertEquals("(b) keep records, as per clause (a) above; and", at("clause (b)"));
        assertEquals("(c) file returns.", at("clause (c)"), "a proviso starting a line ends the last clause");
        assertTrue(at("clause (a)").startsWith("(a) appoint an officer"));
        assertTrue(at("clause (a)").endsWith("(ii) meet the auditors;"));
        assertEquals("(ii) meet the auditors;", at("sub-clause (ii) of clause (a)"));
        assertNull(at("clause (d)"));
    }

    @Test
    void aMarkerCitedInsideASentenceIsNotTheClause() {
        String body = "See clause (b) of paragraph 4. Every NBFC shall: (a) do this; (b) do that.";
        ClauseLocator.Span s = ClauseLocator.locate(body, "clause (b)");
        assertEquals("(b) do that.", body.substring(s.start(), s.end()));
    }

    @Test
    void provisosAndExplanations() {
        assertEquals("Provided that this does not apply to Type I NBFCs.", at("proviso"));
        assertNull(at("second proviso"));
        assertEquals("Explanation 2: A return means a statutory return.", at("Explanation 2"));
        assertEquals("Explanation 1: A record includes an electronic record.", at("Explanation 1"));
    }

    @Test
    void nextLabels() {
        assertEquals(List.of("c"), ClauseLocator.nextLabels("b"));
        assertEquals(List.of("iii"), ClauseLocator.nextLabels("ii"));
        assertEquals(List.of("ii", "j"), ClauseLocator.nextLabels("i"));
        assertEquals(List.of("4"), ClauseLocator.nextLabels("3"));
        assertEquals(List.of("vi", "w"), ClauseLocator.nextLabels("v"));
    }

    @Test
    void noPartIsTheWholeBody() {
        assertEquals(new ClauseLocator.Span(0, BODY.length()), ClauseLocator.locate(BODY, null));
    }
}
