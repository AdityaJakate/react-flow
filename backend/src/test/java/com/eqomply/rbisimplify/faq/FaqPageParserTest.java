package com.eqomply.rbisimplify.faq;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FaqPageParserTest {

    @Test
    void readsEveryQuestionOfRbisArcFaqWithItsLinks() {
        FaqPage page = FaqFixtures.arcsPage();

        assertEquals("179", page.externalId());
        assertEquals("All you wanted to know about ARCs", page.title());
        assertEquals(LocalDate.of(2026, 9, 11), page.issuedOn());
        assertEquals("https://rbidocs.rbi.org.in/rdocs/faqs/PDFs/NBCARC11092026SP13269333FLS333.PDF", page.pdfUrl());
        assertEquals(16, page.items().size());
        assertEquals(List.of("Q1", "Q2", "Q3", "Q4", "Q5", "Q6", "Q7", "Q8", "Q9", "Q10", "Q11", "Q12", "Q13", "Q14", "Q15", "Q16"),
                page.items().stream().map(ParsedFaqItem::no).toList());

        ParsedFaqItem q2 = page.items().get(1);
        assertNull(q2.section());
        assertEquals("Q2. What constitute the permissible business activities for an ARC?", q2.question());
        assertTrue(q2.answer().startsWith("The scope of activities of an ARC is strictly limited to securitisation"));
        assertTrue(q2.answer().endsWith("paragraphs 17 to 23 of the Reserve Bank of India (Asset Reconstruction Companies) Directions, 2025, dated November 28, 2025."));
        FaqCitation link = q2.citations().get(0);
        assertEquals(FaqCitation.ANSWER, link.field());
        assertEquals("https://www.rbi.org.in/scripts/BS_ViewMasDirections.aspx?id=12930", link.url());
        assertEquals("Reserve Bank of India (Asset Reconstruction Companies) Directions, 2025, dated November 28, 2025",
                q2.answer().substring(link.start(), link.end()));

        ParsedFaqItem q16 = page.items().get(15);
        assertEquals(5, q16.answer().split("\n\n").length, "the lead-in and the four points (i) to (iv), each its own paragraph");
        assertTrue(q16.answer().endsWith("(iv) Ensure that KYC related services are not sub-delegated to any third party by the bank/ FI whom the ARC has appointed as the servicing facility provider."));
    }

    @Test
    void keepsSectionsListsAndRbisNumberingAndStopsAtTheAnnex() {
        FaqPage page = FaqFixtures.nbfcsPage();

        assertEquals("All you wanted to know about NBFCs", page.title());
        assertEquals(LocalDate.of(2026, 11, 11), page.issuedOn());
        assertEquals(List.of("1", "2", "3", "4", "14", "15", "19", "47", "48", "56", "Q12", "Q13"),
                page.items().stream().map(ParsedFaqItem::no).toList(),
                "48 ends with a full stop but is the next number; the note before 1 and the [Ref:] line are no questions");

        ParsedFaqItem q3 = page.items().get(2);
        assertEquals("A. Definitions", q3.section());
        assertTrue(q3.answer().endsWith("given below:\n• NBFCs cannot accept demand deposits;\n• NBFCs do not form part of the payment and settlement system and cannot issue cheques drawn on itself;\n• Deposit insurance facility of Deposit Insurance and Credit Guarantee Corporation (DICGC) is not available to depositors of deposit taking NBFCs."));

        ParsedFaqItem q19 = page.items().get(6);
        assertEquals("C. Definition of deposits, Eligible / Ineligible Institutions to accept deposits and Related Matters", q19.section());
        assertTrue(q19.answer().contains("in respect of a ‘Chit’.\n\nThe term 'public deposit' is defined under paragraph 7(14) of the"));

        ParsedFaqItem q56 = page.items().get(9);
        assertEquals(FaqCitation.QUESTION, q56.citations().get(0).field(), "RBI links a Direction inside the question");
        assertTrue(q56.question().substring(q56.citations().get(0).start(), q56.citations().get(0).end()).startsWith("Reserve Bank of India (Non-Banking"));

        ParsedFaqItem q12 = page.items().get(10);
        assertEquals("H. ‘NBFCs not availing public funds and not having any customer interface’", q12.section());
        assertTrue(q12.answer().startsWith("Ans: Since NBFCs holding CoR"), "RBI's words, its 'Ans:' included");
        ParsedFaqItem last = page.items().get(11);
        assertFalse(last.answer().contains("ANNEX"), "the questions end at the annex");
        assertFalse(last.answer().contains("Back to previous page"));
    }

    @Test
    void numberedPointsInsideAnAnswerAreNotQuestions() {
        String html = """
                <h2>Date : Jan 07, 2026</h2><h2>FAQs on Cheque Clearing</h2>
                <div><p><b>1. What is CTS?</b></p><p>It has these parts:</p><p>1. image capture;</p><p>2. image exchange.</p>
                <p><b>2. Who runs it</b></p><p>NPCI.</p></div>
                <a href="javascript:history.back()">Back to previous page</a>""";
        List<ParsedFaqItem> items = FaqPageParser.parse(html, "https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=175").items();

        assertEquals(2, items.size());
        assertEquals("It has these parts:\n\n1. image capture;\n\n2. image exchange.", items.get(0).answer());
        assertEquals("2. Who runs it", items.get(1).question(), "the next number in turn is a question even without '?'");
        assertEquals("NPCI.", items.get(1).answer());
    }

    @Test
    void aSkipInRbisNumberingIsReportedSoAFoldedQuestionIsSeen() {
        String html = """
                <h2>Date : Jan 07, 2026</h2><h2>FAQs</h2>
                <p>1. What is it?</p><p>A thing.</p><p>2. Who runs it.</p><p>NPCI.</p><p>3. When?</p><p>Daily.</p>
                <p>A. Next part</p><p>1. Where?</p><p>Here.</p>""";
        List<ParsedFaqItem> items = FaqPageParser.parse(html, "https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=9").items();
        assertEquals(List.of("1", "3", "1"), items.stream().map(ParsedFaqItem::no).toList(),
                "set like its answers, the full-stop question 2 is read into answer 1: the known risk");
        assertEquals(List.of("3 after 1"), FaqPageParser.numberingGaps(items), "a restart at 1 in a new section is no gap");
        assertEquals(List.of(), FaqPageParser.numberingGaps(FaqFixtures.arcsPage().items()));
    }

    @Test
    void aPageWithoutQuestionsGivesNone() {
        String html = "<h2>Date : Dec 12, 2019</h2><h2>Senior Citizens Savings Scheme, 2004</h2><p><a href=\"/x.pdf\">PDF</a></p>";
        FaqPage page = FaqPageParser.parse(html, "https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=62");
        assertEquals("62", page.externalId());
        assertEquals("Senior Citizens Savings Scheme, 2004", page.title());
        assertTrue(page.items().isEmpty());
    }

    @Test
    void tableRowsInAnAnswerAreOneLineEach() {
        String html = """
                <h2>Date : Mar 05, 2024</h2><h2>UDGAM Portal</h2>
                <p>1. Which banks are on it?</p><table><tr><th>Bank</th><th>Since</th></tr><tr><td>SBI</td><td>2023</td></tr></table>""";
        List<ParsedFaqItem> items = FaqPageParser.parse(html, "https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=166").items();
        assertEquals("Bank | Since\n\nSBI | 2023", items.get(0).answer());
    }
}
