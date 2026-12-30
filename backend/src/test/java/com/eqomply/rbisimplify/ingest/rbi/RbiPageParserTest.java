package com.eqomply.rbisimplify.ingest.rbi;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RbiPageParserTest {

    private static String fixture(String name) throws IOException {
        try (InputStream in = RbiPageParserTest.class.getResourceAsStream("/rbi/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void readsMasterDirectionIntoChaptersAndParagraphs() throws IOException {
        RbiPageParser.Page p = RbiPageParser.parse(fixture("md-13729-part.html"), "https://www.rbi.org.in/Scripts/BS_ViewMasDirections.aspx?id=13729");

        assertEquals("Reserve Bank of India (Commercial Banks – Credit Valuation Adjustment Framework) Directions, 2026", p.title());
        assertEquals("RBI/DOR/2026-27/474 DOR.MRG.REC.No.246/00-00-001/2026-27", p.refNo());
        assertEquals(LocalDate.of(2026, 10, 7), p.issuedOn());
        assertTrue(p.pdfUrl().endsWith("474MD4DC544D5A93B4A8CA3ECBF1AD165EA13.PDF"));
        assertTrue(p.preamble().startsWith("In exercise of the powers conferred by Section 35A"));

        assertEquals(List.of("Chapter I: Preliminary", "Chapter II: Scope of Application", "Chapter III: Approaches for CVA Risk Capital Charge"),
                p.chapters().stream().map(RbiPageParser.Chapter::name).toList());

        List<RbiPageParser.Para> ch1 = p.chapters().get(0).paragraphs();
        assertEquals(List.of("1", "2", "3", "4", "5"), ch1.stream().map(RbiPageParser.Para::no).toList());
        assertEquals("A. Short Title and Commencement", ch1.get(0).heading());
        assertNull(ch1.get(1).heading());
        assertEquals("B. Applicability", ch1.get(2).heading());
        assertEquals("These Directions shall come into effect from April 1, 2027.", ch1.get(1).body());
        // Sub-items and explanations stay with their paragraph.
        assertTrue(ch1.get(3).body().contains("(b) constraints arising from best practices"));
        assertTrue(ch1.get(3).refs().stream().anyMatch(r -> "13159".equals(r.externalId()) && r.kind().equals("Master Direction")));
        assertTrue(ch1.get(3).refs().stream().anyMatch(r -> "13730".equals(r.externalId()) && r.kind().equals("Notification")));

        List<RbiPageParser.Para> ch3 = p.chapters().get(2).paragraphs();
        assertEquals(List.of("7", "8", "9", "11"), ch3.stream().map(RbiPageParser.Para::no).toList());
        assertTrue(ch3.get(1).body().contains("Provided that, the supervisory authority may not permit"));
        assertTrue(ch3.get(2).body().contains(RbiPageParser.FORMULA));
        assertTrue(ch3.get(3).body().contains("Sr. No. | Sector of Counterparty | IG | HY and NR"));
        // The table of contents is not read as text.
        assertFalse(p.chapters().stream().flatMap(c -> c.paragraphs().stream()).anyMatch(x -> x.body().contains("Table of Contents")));
    }

    @Test
    void summaryAndCoverQuoteRbi() throws IOException {
        RbiPageParser.Page p = RbiPageParser.parse(fixture("md-13729-part.html"), "https://www.rbi.org.in/Scripts/BS_ViewMasDirections.aspx?id=13729");
        List<String> s = RbiTextFacts.summary(p);
        assertEquals("Who it covers: These Directions shall be applicable to Commercial Banks (hereinafter collectively referred to as 'banks' and individually as a 'bank').", s.get(0));
        assertEquals("When it starts: These Directions shall come into effect from April 1, 2027.", s.get(1));
        assertTrue(s.get(2).startsWith("What it covers: Chapter I: Preliminary; Chapter II: Scope of Application"));
        assertEquals(Set.of("SCB"), RbiTextFacts.coverTypes(RbiTextFacts.coverSentence(p)).types());
    }

    @Test
    void readsNotification() throws IOException {
        RbiPageParser.Page p = RbiPageParser.parse(fixture("notification-13740.html"), "https://www.rbi.org.in/Scripts/NotificationUser.aspx?Id=13740&Mode=0");
        assertEquals("RBI/2026-27/294 DOR.MRG.REC.No.248/00-00-020/2026-27", p.refNo());
        assertEquals(LocalDate.of(2026, 10, 19), p.issuedOn());
        assertEquals(1, p.chapters().size());
        List<RbiPageParser.Para> ps = p.chapters().get(0).paragraphs();
        assertEquals(List.of("1", "2", "3", "4"), ps.stream().map(RbiPageParser.Para::no).toList());
        assertTrue(ps.get(2).body().endsWith("(ii) The amended instructions shall come into effect immediately upon issuance."));
        assertFalse(ps.get(3).body().contains("Sunil"), "the signature is not part of the text");
        assertTrue(p.refs().stream().anyMatch(r -> "13136".equals(r.externalId())));

        List<String> s = RbiTextFacts.summary(p);
        assertEquals("When it starts: The amended instructions shall come into effect immediately upon issuance.", s.get(0));
        assertTrue(s.get(1).startsWith("Please refer to Section C on ‘Limits for Non-Option Derivative Contracts’"));
        assertTrue(s.get(2).startsWith("Para 4: Section C on ‘Limits for Non-Option Derivative Contracts’"));
        assertNull(RbiTextFacts.coverSentence(p), "this notification names no addressee");
    }

    @Test
    void coverTypesLeaveOutExclusions() {
        assertEquals(Set.of("SCB"), RbiTextFacts.coverTypes("All Commercial Banks (excluding Regional Rural Banks, Small Finance Banks)").types());
        assertEquals(Set.of("SCB"), RbiTextFacts.coverTypes("All Scheduled Commercial Banks other than RRBs").types());
        assertEquals(Set.of("UCB"), RbiTextFacts.coverTypes("All Primary (Urban) Co-operative Banks").types());
        assertEquals(Set.of("NBFC", "ARC"), RbiTextFacts.coverTypes("These Directions shall apply to all NBFCs and Asset Reconstruction Companies.").types());
        assertNull(RbiTextFacts.coverTypes("These Directions shall apply to all Authorised Persons."));
    }

    @Test
    void docTypeFromTitle() {
        assertEquals("Amendment", RbiImportService.docType("Reserve Bank of India (Commercial Banks - Miscellaneous) Second Amendment Directions, 2026"));
        assertEquals("Master Circular", RbiImportService.docType("Master Circular - Housing Finance for UCBs"));
        assertEquals("Circular", RbiImportService.docType("Lending to Micro, Small and Medium Enterprises"));
    }

    @Test
    void paragraphNumbersKeepTheirWholeForm() {
        String html = "<html><body><main><h2>Directions</h2><div>"
                + "<p>Madam / Dear Sir,</p>"
                + "<p>5. Fair practices</p>"
                + "<p>5.1 The NBFC shall convey the sanction in writing.</p>"
                + "<p>5.1.2 The sanction letter shall state the annualised rate.</p>"
                + "<p>5.2. Changes shall be notified to the borrower.</p>"
                + "<p>12A. The NBFC shall publish its fair practices code.</p>"
                + "<p>5 crore is the limit for such loans, as part of 12A.</p>"
                + "<p>13. Repeal.</p>"
                + "</div></main></body></html>";
        RbiPageParser.Page p = RbiPageParser.parse(html, "https://www.rbi.org.in/");
        List<RbiPageParser.Para> ps = p.chapters().get(0).paragraphs();
        assertEquals(List.of("5", "5.1", "5.1.2", "5.2", "12A", "13"), ps.stream().map(RbiPageParser.Para::no).toList());
        assertEquals("The NBFC shall convey the sanction in writing.", ps.get(1).body(), "the number is not part of the text");
        assertTrue(ps.get(4).body().endsWith("5 crore is the limit for such loans, as part of 12A."), "\"5 crore\" is no paragraph number");
    }

    @Test
    void annexesAfterTheSignOffAreReadAsTheirOwnChapters() throws IOException {
        RbiPageParser.Page p = RbiPageParser.parse(fixture("circular-with-annexes.html"), "https://www.rbi.org.in/Scripts/NotificationUser.aspx?Id=1");
        assertEquals(LocalDate.of(2026, 11, 3), p.issuedOn());
        assertEquals(List.of("Opening text", "Annex I", "Annex II: Checklist for the Board"),
                p.chapters().stream().map(RbiPageParser.Chapter::name).toList());
        List<RbiPageParser.Para> body = p.chapters().get(0).paragraphs();
        assertEquals(List.of("1", "2", "3", "4"), body.stream().map(RbiPageParser.Para::no).toList());
        assertTrue(body.stream().noneMatch(x -> x.body().contains("Yours faithfully") || x.body().contains("Kumar") || x.body().contains("Encl")),
                "the sign-off, the signature and the enclosure line are not text");

        List<RbiPageParser.Para> annex1 = p.chapters().get(1).paragraphs();
        assertEquals(List.of("Annex I", "1", "2"), annex1.stream().map(RbiPageParser.Para::no).toList(),
                "unnumbered annex text is cited by the annex's name");
        assertTrue(annex1.get(0).body().startsWith("Format for reporting large exposures"));
        assertTrue(annex1.get(0).body().contains("Sr. No. | Name of counterparty | Exposure (₹ crore)"), "the table is kept as rows");
        assertEquals("The NBFC shall report each counterparty whose exposure is 10 per cent or more of its Tier I capital.", annex1.get(1).body());

        List<RbiPageParser.Para> annex2 = p.chapters().get(2).paragraphs();
        assertEquals(1, annex2.size());
        assertEquals("Annex II", annex2.get(0).no());
        assertTrue(annex2.get(0).body().contains("(a) Whether the exposure limits were breached during the year."));
        assertTrue(annex2.get(0).body().contains("Note: The checklist is indicative."));
    }

    @Test
    void aSignOffWithNoAnnexStillEndsTheText() throws IOException {
        RbiPageParser.Page p = RbiPageParser.parse(fixture("notification-13740.html"), "https://www.rbi.org.in/Scripts/NotificationUser.aspx?Id=13740");
        assertEquals(1, p.chapters().size(), "nothing after the sign-off starts an annex");
        assertTrue(RbiPageParser.ANNEX.matcher("Annexure - 2: Format").matches());
        assertTrue(RbiPageParser.ANNEX.matcher("APPENDIX A").matches());
        assertFalse(RbiPageParser.ANNEX.matcher("Annual report of the bank").matches());
    }
}
