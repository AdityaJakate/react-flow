package com.eqomply.rbisimplify.crosswalk;

import com.eqomply.rbisimplify.ingest.rbi.RbiPageParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RepealAnnexParserTest {

    /** RBI's KYC Direction page, read by the same parser the RBI import uses, then searched for its repeal list. */
    @Test
    void readsTheRepealAppendixOfTheKycDirectionAsTheImportStoresIt() throws IOException {
        RbiPageParser.Page page = RbiPageParser.parse(fixture("md-11566-repeal-appendix.html"),
                "https://www.rbi.org.in/Scripts/BS_ViewMasDirections.aspx?id=11566");
        List<StoredParagraph> stored = page.chapters().stream().flatMap(c -> c.paragraphs().stream())
                .map(p -> new StoredParagraph(p.no(), p.heading(), p.body())).toList();

        List<RepealedCircular> rows = RepealAnnexParser.parse(stored);

        assertEquals(7, rows.size());
        assertEquals(new RepealedCircular(1, "DBOD.BP.BC.92/C.469-76", LocalDate.of(1976, 8, 12), null, null), rows.get(0));
        assertEquals(new RepealedCircular(3, "DBOD.BP.BC.114/C.469 (81)-91", LocalDate.of(1991, 4, 19), null, null), rows.get(2));
        assertEquals(new RepealedCircular(7, "DBOD.No.GC.BC.46/17.04.001", LocalDate.of(1994, 4, 22), null, null), rows.get(6));
    }

    @Test
    void readsCellsByTheirHeaderInAnyOrderAndKeepsRbisWords() {
        List<RepealedCircular> rows = RepealAnnexParser.parse(List.of(
                para("", "Annex III", """
                        List of circulars repealed
                        Sl. No. | Date | Circular No. | Subject
                        1. | July 1, 2015 | DNBR.PD.CC.No.002/03.10.001/2014-15 | Non-Banking Financial Companies - Corporate Governance
                        2 | 01-04-2016 | DNBR (PD) CC.No.077/03.10.001/2015-16 | Housing Finance""")));

        assertEquals(2, rows.size());
        assertEquals(new RepealedCircular(1, "DNBR.PD.CC.No.002/03.10.001/2014-15", LocalDate.of(2015, 7, 1),
                "Non-Banking Financial Companies - Corporate Governance", null), rows.get(0));
        assertNull(rows.get(1).date(), "a date RBI's date reader can't read is left out, not guessed");
        assertEquals("Housing Finance", rows.get(1).title());
    }

    @Test
    void withoutAHeaderEachCellIsReadByItsShape() {
        List<RepealedCircular> rows = RepealAnnexParser.parse(List.of(para("90", null, """
                The following circulars stand withdrawn:
                4 | DBR.No.BP.BC.58/21.06.201/2014-15 | Leverage Ratio Statement | January 8, 2015""")));

        assertEquals(List.of(new RepealedCircular(4, "DBR.No.BP.BC.58/21.06.201/2014-15", LocalDate.of(2015, 1, 8),
                "Leverage Ratio Statement", null)), rows);
    }

    @Test
    void namesTheParagraphThatQuotesTheCircularElsewhereInTheText() {
        List<RepealedCircular> rows = RepealAnnexParser.parse(List.of(
                para("12", null, "Banks shall continue to follow circular DBOD. BP.BC.92/C.469-76 for old accounts."),
                para("", null, """
                        List of Circulars repealed with the issuance of these Directions
                        Sr.No. | Circular No. | Date
                        1 | DBOD.BP.BC.92/C.469-76 | August 12, 1976
                        2 | DBOD.GC.BC.62/c.408(A)/87 | November 11, 1987""")));

        assertEquals("12", rows.get(0).namedInPara(), "spacing and dots are ignored when comparing numbers");
        assertNull(rows.get(1).namedInPara());
    }

    @Test
    void tablesOutsideARepealListAndTheTextAfterTheListAreIgnored() {
        List<RepealedCircular> rows = RepealAnnexParser.parse(List.of(
                para("5", null, """
                        Returns to be filed:
                        Return | Frequency
                        DNBS01 | Quarterly"""),
                para("", "List of Circulars consolidated", """
                        Sr.No. | Circular No. | Date
                        1 | DBOD.BP.BC.92/C.469-76 | August 12, 1976
                        Annex IV
                        Name | Date
                        Format X | August 12, 1976""")));

        assertEquals(1, rows.size(), "a heading on the paragraph starts the list; the first plain line ends it");
        assertTrue(RepealAnnexParser.parse(List.of(para("1", null, "No tables here."))).isEmpty());
    }

    @Test
    void keyKeepsOnlyLettersAndDigits() {
        assertEquals("dorcrerecno0521041722025", RepealAnnexParser.key("DOR.CRE.REC.No. 05/21.04.172/2025"));
        assertEquals("", RepealAnnexParser.key(null));
    }

    private static StoredParagraph para(String no, String heading, String body) {
        return new StoredParagraph(no, heading, body);
    }

    private static String fixture(String name) throws IOException {
        try (InputStream in = RepealAnnexParserTest.class.getResourceAsStream("/rbi/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
