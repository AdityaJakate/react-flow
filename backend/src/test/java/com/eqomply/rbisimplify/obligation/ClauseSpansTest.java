package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** TEST DATA: every paragraph text here was written for these tests in RBI's style; none is an RBI paragraph. */
class ClauseSpansTest {

    private static List<String> labels(String body) {
        return ClauseSpans.of(body).stream().map(ClauseSpans.ClauseSpan::label).toList();
    }

    private static String text(String body, String label) {
        ClauseSpans.ClauseSpan s = ClauseSpans.find(ClauseSpans.of(body), label);
        return s == null ? null : s.in(body);
    }

    @Test
    void numberedThenLetteredThenRoman() {
        String body = "(1) Every NBFC shall put in place a Board approved policy, which shall cover:\n"
                + "(a) the limits on exposure;\n(b) the reporting of breaches, namely:\n(i) to the Board, within 7 days;\n"
                + "(ii) to RBI, within 15 days; and\n(c) the review of the policy.\n(2) The policy shall be reviewed every year.";
        assertEquals(List.of("(1)", "(1)(a)", "(1)(b)", "(1)(b)(i)", "(1)(b)(ii)", "(1)(c)", "(2)"), labels(body));
        assertEquals("(ii) to RBI, within 15 days; and", text(body, "(1)(b)(ii)"));
        assertTrue(text(body, "(1)").endsWith("(c) the review of the policy."));
        assertEquals("(2) The policy shall be reviewed every year.", text(body, "(2)"));
        assertTrue(text(body, "(1)(b)").startsWith("(b) the reporting") && text(body, "(1)(b)").endsWith("within 15 days; and"));
    }

    @Test
    void clausesOnOneLineAfterAColon() {
        String body = "An NBFC shall: (a) appoint a Principal Officer; (b) file the report within 7 days; and (c) keep the records for five years.";
        assertEquals(List.of("(a)", "(b)", "(c)"), labels(body));
        assertEquals("(b) file the report within 7 days; and", text(body, "(b)"));
        assertEquals("(c) keep the records for five years.", text(body, "(c)"));
    }

    @Test
    void aMarkerCitedInsideASentenceIsNotAClause() {
        String body = "Subject to clause (b) of paragraph 4 and sub-clauses (ii), (iii) and (iv) above, the NBFC shall: (a) do this; (b) do that.";
        assertEquals(List.of("(a)", "(b)"), labels(body));
        assertEquals("(b) do that.", text(body, "(b)"));
        assertEquals(List.of(), labels("Section 45-IA(1) of the RBI Act, 1934 (2 of 1934) applies."), "statute references are no clauses");
    }

    @Test
    void outOfSequenceMarkersAreNotClauses() {
        String body = "The entity shall report (c) the amount.";
        assertEquals(List.of(), labels(body), "(c) can't start a series");
    }

    @Test
    void letterIAfterHIsALetter() {
        StringBuilder b = new StringBuilder("The policy shall cover:\n");
        for (char c = 'a'; c <= 'j'; c++) b.append('(').append(c).append(") item ").append(c).append(";\n");
        List<String> l = labels(b.toString());
        assertEquals(10, l.size());
        assertEquals("(i)", l.get(8));
        assertEquals("(j)", l.get(9), "(j) follows the letter (i), not a roman clause");
        assertTrue(ClauseSpans.of(b.toString()).stream().allMatch(s -> s.depth() == 0));
    }

    @Test
    void romanClausesAtTheTop() {
        String body = "(i) The Board shall approve the plan.\n(ii) The plan shall be placed on the website.\n(iii) The plan shall be reviewed.\n"
                + "(iv) Deviations shall be reported.\n(v) Records shall be kept.\n(vi) The CCO shall certify it.";
        assertEquals(List.of("(i)", "(ii)", "(iii)", "(iv)", "(v)", "(vi)"), labels(body));
    }

    @Test
    void insertedClausesFollowTheOneTheyWerePutAfter() {
        String body = "The NBFC shall:\n(a) do one thing;\n(b) do another;\n(ba) do the inserted thing;\n(c) do the last thing.";
        assertEquals(List.of("(a)", "(b)", "(ba)", "(c)"), labels(body));
        String numbers = "(1) First.\n(1A) Inserted by an amendment.\n(2) Second.";
        assertEquals(List.of("(1)", "(1A)", "(2)"), labels(numbers));
    }

    @Test
    void lineStartMarkersWithoutBrackets() {
        String body = "The documents to be obtained are:\na) proof of identity;\nb) proof of address;\nc) a recent photograph.";
        assertEquals(List.of("(a)", "(b)", "(c)"), labels(body));
        String roman = "The REs shall ensure that:\ni. the KYC policy is approved;\nii. it is reviewed annually.";
        assertEquals(List.of("(i)", "(ii)"), labels(roman));
        assertEquals(List.of(), labels("2. The first line\n3. The second line"), "\"2. \" at a line start is a paragraph number");
    }

    @Test
    void paragraphProvisosAndTheirOrdinals() {
        String body = "Every NBFC shall report frauds to RBI within 14 days.\nProvided that frauds below ₹1 lakh may be reported quarterly.\n"
                + "Provided further that frauds involving staff shall be reported at once.";
        assertEquals(List.of("proviso", "second proviso"), labels(body));
        assertEquals("Provided that frauds below ₹1 lakh may be reported quarterly.", text(body, "proviso"));
        assertEquals("Provided that frauds below ₹1 lakh may be reported quarterly.", text(body, "first proviso"));
        assertEquals("Provided further that frauds involving staff shall be reported at once.", text(body, "second proviso"));
        assertEquals("Provided that frauds below ₹1 lakh may be reported quarterly.", text(body, "Proviso"));
    }

    @Test
    void aProvisoAfterASemicolonBelongsToTheClause() {
        String body = "The NBFC shall:\n(a) file the return monthly; Provided that a small NBFC may file it quarterly;\n(b) keep a copy.";
        assertEquals(List.of("(a)", "(a) proviso", "(b)"), labels(body));
        assertEquals("Provided that a small NBFC may file it quarterly;", text(body, "(a) proviso"));
        assertEquals("Provided that a small NBFC may file it quarterly;", text(body, "proviso to clause (a)"));
        assertEquals("(b) keep a copy.", text(body, "(b)"), "the next clause ends the clause's proviso");
    }

    @Test
    void aProvisoStartingALineEndsTheClauses() {
        String body = "An NBFC shall:\n(a) appoint an officer;\n(b) file returns.\nProvided that this does not apply to Type I NBFCs.";
        assertEquals(List.of("(a)", "(b)", "proviso"), labels(body));
        assertEquals("(b) file returns.", text(body, "(b)"));
    }

    @Test
    void explanations() {
        String body = "The NBFC shall keep records of every transaction.\nExplanation 1: A record includes an electronic record.\n"
                + "Explanation 2: A transaction includes a deposit.";
        assertEquals(List.of("Explanation 1", "Explanation 2"), labels(body));
        assertEquals("Explanation 2: A transaction includes a deposit.", text(body, "Explanation 2"));
        String one = "The limit is ₹5 crore. Explanation.\u2014 For this paragraph, a group means entities under common control.";
        assertEquals(List.of("Explanation"), labels(one));
        String roman = "Text of the duty.\nExplanation I.- First note.\nExplanation II.- Second note.";
        assertEquals("Explanation II.- Second note.", text(roman, "Explanation 2"), "a roman number compares as its figure");
        assertEquals(List.of(), labels("RBI may ask for an Explanation of the delay."), "the word inside a sentence is not one");
    }

    @Test
    void clausesInsideAProviso() {
        String body = "The bank shall close the account.\nProvided that the bank may keep it open where:\n(a) a court has ordered it; or\n(b) RBI has allowed it.";
        assertEquals(List.of("proviso", "proviso (a)", "proviso (b)"), labels(body));
        assertEquals("(b) RBI has allowed it.", text(body, "proviso (b)"));
    }

    @Test
    void uppercaseAndNestedNumbers() {
        String body = "(1) The policy shall provide for:\n(A) the limits; and\n(B) the reviews.\n(2) It shall be published.";
        assertEquals(List.of("(1)", "(1)(A)", "(1)(B)", "(2)"), labels(body));
    }

    @Test
    void findByASuffixWhenOnlyOneFits() {
        String body = "(1) The NBFC shall:\n(a) do this;\n(b) do that, namely:\n(i) first;\n(ii) second.\n(2) Nothing else.";
        assertEquals("(ii) second.", text(body, "(ii)"), "(ii) alone is (1)(b)(ii) when no other (ii) exists");
        assertEquals("(ii) second.", text(body, "(b)(ii)"));
        assertNull(text(body, "(c)"));
        assertNull(text(body, "(1)(c)"));
        String twice = "(a) First:\n(i) one;\n(ii) two;\n(b) Second:\n(i) three;\n(ii) four.";
        assertNull(text(twice, "(ii)"), "(ii) fits two clauses, so neither");
        assertEquals("(ii) four.", text(twice, "(b)(ii)"));
    }

    @Test
    void innermostClauseHoldingASpan() {
        String body = "(1) The NBFC shall:\n(a) report frauds within 14 days;\n(b) keep records.";
        List<ClauseSpans.ClauseSpan> spans = ClauseSpans.of(body);
        int at = body.indexOf("report frauds");
        assertEquals("(1)(a)", ClauseSpans.innermost(spans, at, at + 10).label());
        assertEquals("(1)", ClauseSpans.innermost(spans, body.indexOf("(a)"), body.length()).label(), "a span over two clauses is in their parent");
        assertNull(ClauseSpans.innermost(ClauseSpans.of("No clauses here."), 0, 3));
    }

    @Test
    void noTextNoClauses() {
        assertEquals(List.of(), ClauseSpans.of(null));
        assertEquals(List.of(), ClauseSpans.of("  "));
        assertEquals(List.of(), labels("Every NBFC shall report frauds within 14 days."));
    }

    @Test
    void spansNeverEndInSpacesAndStayInsideTheirParent() {
        String body = "(1) Lead in:\n  (a) one;  \n  (b) two.   \n(2) Next.  ";
        List<ClauseSpans.ClauseSpan> spans = ClauseSpans.of(body);
        for (ClauseSpans.ClauseSpan s : spans) {
            assertFalse(Character.isWhitespace(body.charAt(s.end() - 1)), s.label());
            if (s.depth() > 0) assertTrue(spans.stream().anyMatch(p -> p.depth() == s.depth() - 1 && p.contains(s.start(), s.end())), s.label());
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "(1)(b)|(1)(b)", "(1) (b)|(1)(b)", "clause (b)|(b)", "Proviso|proviso", "first proviso|proviso",
            "Second Proviso|second proviso", "Explanation I|explanation 1", "Explanation (ii)|explanation 2",
            "proviso to clause (b)|(b) proviso", "second proviso to sub-clause (ii)|(ii) second proviso"})
    void normalise(String label, String expected) {
        assertEquals(expected, ClauseSpans.normalise(label));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "clause (b)|(b)", "sub-clause (ii) of clause (a)|(a)(ii)", "sub-paragraph (3)|(3)", "item (iv)|(iv)",
            "second proviso|second proviso", "Explanation 1|Explanation 1"})
    void fromAmendmentParts(String part, String label) {
        assertEquals(label, ClauseSpans.fromPart(part));
        assertNull(ClauseSpans.fromPart(null));
    }

    @Test
    void addressSuffix() {
        assertEquals("(1)(b)", ClauseSpans.suffix("(1)(b)"));
        assertEquals(" proviso", ClauseSpans.suffix("proviso"));
        assertEquals(" Explanation 1", ClauseSpans.suffix("Explanation 1"));
        assertEquals("", ClauseSpans.suffix(null));
    }

    @Test
    void theParagraphsOwnWordsAfterTheLastClauseAreNotInIt() {
        String body = "The NBFC shall:\n(a) report frauds;\n(b) keep records.\nThis paragraph shall not apply to Base Layer NBFCs.";
        assertEquals("(b) keep records.", text(body, "(b)"));
        String wrapped = "The NBFC shall:\n(a) report frauds to RBI and\nThe Board within 14 days;\n(b) keep records.";
        assertEquals("(a) report frauds to RBI and\nThe Board within 14 days;", text(wrapped, "(a)"), "only after a full stop");
    }
    @Test
    void romanListInsideClauseH() {
        String body = "In these Directions:\n(a) a;\n(b) b;\n(c) c;\n(d) d;\n(e) e;\n(f) f;\n(g) g;\n"
                + "(h) the following accounts, namely:\n(i) savings accounts;\n(ii) current accounts;\n(j) the last term.";
        assertEquals("(i) savings accounts;", text(body, "(h)(i)"));
        assertEquals("(ii) current accounts;", text(body, "(h)(ii)"));
        assertEquals("(j) the last term.", text(body, "(j)"));
        String letters = "In these Directions:\n(a) a;\n(b) b;\n(c) c;\n(d) d;\n(e) e;\n(f) f;\n(g) g;\n(h) h;\n(i) eye;\n(j) jay.";
        assertEquals("(i) eye;", text(letters, "(i)"), "a letter (i) between (h) and (j) stays a letter");
        assertNull(ClauseSpans.find(ClauseSpans.of(letters), "(h)(i)"));
    }

    @Test
    void clausesInsertedAfterRomanOnes() {
        String body = "The NBFC shall:\n(i) report frauds;\n(ia) report attempted frauds;\n(ii) keep records;\n(iia) keep copies;\n(iii) review them.";
        assertEquals(List.of("(i)", "(ia)", "(ii)", "(iia)", "(iii)"), labels(body));
        assertEquals("(i) report frauds;", text(body, "(i)"));
        assertEquals("(iia) keep copies;", text(body, "(iia)"));
    }

    @Test
    void aProvisoOnTheLineAfterAColonBelongsToThatClause() {
        String body = "Banks shall:\n(a) report monthly;\n(b) keep records for eight years:\nProvided that records of closed accounts may be kept for five years.";
        assertTrue(text(body, "(b)").startsWith("(b) keep records for eight years:"), "a clause holds its own proviso");
        assertEquals("Provided that records of closed accounts may be kept for five years.", text(body, "(b) proviso"));
        assertTrue(labels(body).contains("(b) proviso") && !labels(body).contains("proviso"), "not the paragraph's own proviso");
    }
}
