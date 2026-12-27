package com.eqomply.rbisimplify.faq;

import com.eqomply.rbisimplify.faq.FaqLinker.FaqLinkRow;
import com.eqomply.rbisimplify.faq.FaqLinker.LinkableDocument;
import com.eqomply.rbisimplify.faq.FaqLinker.LinkableItem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.eqomply.rbisimplify.faq.FaqLinkKind.OUR_MAPPING;
import static com.eqomply.rbisimplify.faq.FaqLinkKind.RBI_CITES;
import static org.junit.jupiter.api.Assertions.*;

/** RBI's ARC and NBFC FAQs (the fixtures) against our documents with their real titles and RBI addresses. */
class FaqLinkerTest {
    static final String MD = "https://www.rbi.org.in/Scripts/BS_ViewMasDirections.aspx?id=";

    static final LinkableDocument REG = doc(1, "reg", "Reserve Bank of India (Non-Banking Financial Companies – Registration, Exemptions and Framework for Scale Based Regulation) Directions, 2025",
            MD + "12965", "RBI/DOR/2025-26/338 · DOR.RRC.REC.No.250/03.10.001/2025-26", List.of("51", "52", "57(1)", "57(2)", "69"));
    static final LinkableDocument DEPOSITS = doc(2, "md-12958", "Reserve Bank of India (Non-Banking Financial Companies – Acceptance of Public Deposits) Directions, 2025",
            MD + "12958", null, List.of());
    static final LinkableDocument ARC = doc(3, "md-12930", "Reserve Bank of India (Asset Reconstruction Companies) Directions, 2025",
            MD + "12930", null, List.of("17", "18", "19", "20", "21", "22", "23", "33", "65", "140", "141"));
    static final LinkableDocument ARC_KYC = doc(4, "md-12927", "Reserve Bank of India (Asset Reconstruction Companies – Know Your Customer) Directions, 2025",
            MD + "12927", null, List.of("21", "59"));
    static final LinkableDocument CB_KYC = doc(5, "md-13141", "Reserve Bank of India (Commercial Banks – Know Your Customer) Directions, 2025",
            MD + "13141", null, List.of());
    static final LinkableDocument CREDIT = doc(6, "md-12957", "Reserve Bank of India (Non-Banking Financial Companies – Credit Facilities) Directions, 2025",
            MD + "12957", null, List.of("105", "106(1)", "106(2)"));
    static final LinkableDocument NBFC_KYC = doc(7, "kyc", "Reserve Bank of India (Non-Banking Financial Companies – Know Your Customer) Directions, 2025",
            MD + "12943", "RBI/DOR/2025-26/361 · DOR.AML.REC.No.280/14.01.003/2025-26", List.of("10"));
    static final FaqLinker LINKER = new FaqLinker(List.of(REG, DEPOSITS, ARC, ARC_KYC, CB_KYC, CREDIT, NBFC_KYC));

    @Test
    void arcFaqCitesParagraphsByRbisOwnLinks() {
        List<ParsedFaqItem> arcs = FaqFixtures.arcsPage().items();

        assertEquals(Set.of("1|52|RBI text", "1|57(1)|RBI text", "2|null|RBI text"), keys(links(arcs, 0)),
                "Q1: 'paragraph 52 of the <link>', 'paragraph 57 of the Directions ibid' (we hold 57(1), 57(2)), and a link with no paragraph");
        assertTrue(links(arcs, 0).stream().anyMatch(r -> "57(1)".equals(r.para())
                && r.matchedOn().startsWith("RBI's FAQ names paragraph 57 of \"Reserve Bank of India (Non-Banking Financial Companies – Registration")
                && r.matchedOn().endsWith("; we hold it as paragraph 57(1)")));
        assertEquals(Set.of("3|17|RBI text", "3|18|RBI text", "3|19|RBI text", "3|20|RBI text", "3|21|RBI text", "3|22|RBI text", "3|23|RBI text"),
                keys(links(arcs, 1)), "Q2: 'paragraphs 17 to 23 of the'");
        assertEquals(Set.of("3|140|RBI text", "3|141|RBI text"), keys(links(arcs, 7)), "Q8: 'paragraphs 140 and 141 of the'");
        assertEquals(Set.of("3|65|RBI text"), keys(links(arcs, 9)), "Q10: 'Paragraph 65(1) of the', held as 65");
        assertEquals(Set.of("4|null|RBI text"), keys(links(arcs, 12)), "Q13 names the ARC KYC Directions without a paragraph");
        assertEquals(Set.of("4|59|RBI text", "4|21|RBI text"), keys(links(arcs, 13)), "Q14: 'Section 59 of the', 'Section 21 of the'");
        assertEquals(Set.of("4|59|RBI text"), keys(links(arcs, 14)),
                "Q15: 'Paragraphs 37-40 and Chapter IV, respectively, of the' is not read; the paragraph link drops the document-wide one");
        assertTrue(links(arcs, 2).isEmpty(), "Q3 names no Direction");
    }

    @Test
    void aParagraphWeDoNotHoldLeavesADocumentLinkThatSaysSo() {
        List<ParsedFaqItem> nbfcs = FaqFixtures.nbfcsPage().items();
        List<FaqLinkRow> q19 = links(nbfcs, 6);
        assertEquals(Set.of("2|null|RBI text"), keys(q19));
        assertTrue(q19.get(0).matchedOn().endsWith("; we don't hold paragraph 7(14)'s text"));
        assertEquals(Set.of("6|106(1)|RBI text"), keys(links(nbfcs, 4)), "Q14: 'paragraph 106 of the', held as its first sub-paragraph");
    }

    @Test
    void citationsInTheQuestionCountAndParaWorksAsParagraph() {
        List<ParsedFaqItem> nbfcs = FaqFixtures.nbfcsPage().items();
        assertEquals(Set.of("1|51|RBI text", "6|null|RBI text"), keys(links(nbfcs, 9)),
                "Q56: 'under para 51 of the <link>' in the question and 'para 51 of our ‘<link>' in the answer");
    }

    @Test
    void titlesAndReferenceNumbersWithoutALinkAlsoCite() {
        FaqLinkRow byTitle = LINKER.links(item("Do NBFCs follow it?",
                "Yes, see paragraph 10 of the Reserve Bank of India (Non-Banking Financial Companies - Know Your Customer) Directions, 2025.")).get(0);
        assertEquals(7, byTitle.documentId());
        assertEquals("10", byTitle.para());
        assertEquals(RBI_CITES, byTitle.kind());

        FaqLinkRow byRef = LINKER.links(item("Which circular?", "The circular DOR.AML.REC.No.280/14.01.003/2025-26 applies.")).get(0);
        assertEquals(7, byRef.documentId());
        assertNull(byRef.para());
    }

    @Test
    void ourMappingNeedsTheThemeInTheQuestionAndTheEntityInTheFaq() {
        LinkableItem arcKyc = new LinkableItem(9, "All you wanted to know about ARCs", "Q20. Is periodic updation of KYC needed for ARCs?",
                "Yes, as for other customers.", List.of());
        List<FaqLinkRow> rows = LINKER.links(arcKyc);
        assertEquals(1, rows.size(), "the ARC KYC Directions only, not the KYC Directions of banks or NBFCs");
        assertEquals(new FaqLinkRow(9, 4, null, OUR_MAPPING,
                "Our mapping: the question is about \"Know Your Customer\" and the FAQ about Asset Reconstruction Companies"), rows.get(0));

        LinkableItem vague = new LinkableItem(10, "General", "Q1. What is Know Your Customer?", "It is a process.", List.of());
        assertTrue(LINKER.links(vague).isEmpty(), "the FAQ names no entity, so none of the KYC Directions (banks, NBFCs, ARCs) is picked");

        List<FaqLinkRow> arcFaqQ14 = links(FaqFixtures.arcsPage().items(), 13);
        assertTrue(arcFaqQ14.stream().noneMatch(r -> r.kind() == OUR_MAPPING), "a document the question cites is never also mapped");
    }

    @Test
    void helpers() {
        assertEquals(List.of("17", "18", "19", "20"), FaqLinker.expand("17 to 20"));
        assertEquals(List.of("140", "141"), FaqLinker.expand("140 and 141"));
        assertEquals(List.of("65(1)"), FaqLinker.expand("65(1)"));
        assertEquals(List.of("37", "38", "39", "40"), FaqLinker.expand("37-40"));
        assertEquals("65", FaqLinker.resolve(List.of("64", "65"), "65(1)"));
        assertEquals("106(1)", FaqLinker.resolve(List.of("106(1)", "106(2)"), "106"));
        assertNull(FaqLinker.resolve(List.of("1"), "7(14)"));
        assertEquals("bs_viewmasdirections.aspx:12930", FaqLinker.sourceKey("https://rbi.org.in/scripts/BS_ViewMasDirections.aspx?id=12930"));
        assertEquals("notificationuser.aspx:13407", FaqLinker.sourceKey("https://www.rbi.org.in/Scripts/NotificationUser.aspx?Id=13407&Mode=0"));
        assertNull(FaqLinker.sourceKey("https://pravaah.rbi.org.in"));
        assertNull(FaqLinker.sourceKey("https://example.com/BS_ViewMasDirections.aspx?id=12930"));
    }

    private static List<FaqLinkRow> links(List<ParsedFaqItem> items, int index) {
        ParsedFaqItem it = items.get(index);
        return LINKER.links(new LinkableItem(index, "FAQ", it.question(), it.answer(), it.citations()));
    }

    private static LinkableItem item(String question, String answer) {
        return new LinkableItem(1, "FAQ", question, answer, List.of());
    }

    private static Set<String> keys(List<FaqLinkRow> rows) {
        return rows.stream().map(r -> r.documentId() + "|" + r.para() + "|" + r.kind().label()).collect(Collectors.toSet());
    }

    private static LinkableDocument doc(long id, String code, String title, String url, String refNo, List<String> paras) {
        return new LinkableDocument(id, code, title, "Master Direction", url, refNo, paras);
    }
}
