package com.eqomply.rbisimplify.crosswalk;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static com.eqomply.rbisimplify.crosswalk.WithdrawnListSection.*;
import static org.junit.jupiter.api.Assertions.*;

class WithdrawnListParserTest {
    static final String PAGE = "https://www.rbi.org.in/Scripts/NotificationUserWithdrawnCircular.aspx";

    /** Real rows of all three sections of RBI's page, read 26 Dec 2026 (see the fixture's header). */
    @Test
    void readsAllThreeSectionsIncludingTheHiddenOnes() throws IOException {
        List<WithdrawnCircular> rows = WithdrawnListParser.parse(fixture(), PAGE);

        assertEquals(4, rows.stream().filter(r -> r.section() == RRA_2_0).count());
        assertEquals(6, rows.stream().filter(r -> r.section() == REGULATION).count());
        assertEquals(5, rows.stream().filter(r -> r.section() == SUPERVISION).count());
        assertEquals(15, rows.size());
    }

    @Test
    void rra20RowsHaveNoNumberButADepartmentAndKeepTheirPlace() throws IOException {
        List<WithdrawnCircular> rra = section(RRA_2_0);

        assertEquals(new WithdrawnCircular(RRA_2_0, 1, null,
                "Introduction of a new type of semi-closed Prepaid Payment Instrument (PPI) – PPIs upto ₹10,000/- with loading only from bank account",
                LocalDate.of(2019, 12, 24), "Department of Payment and Settlement Systems", null, null), rra.get(0));
        assertEquals(new WithdrawnCircular(RRA_2_0, 2, null, "Real Time Gross Settlement (RTGS) System – Increase in operating hours",
                LocalDate.of(2019, 8, 21), "Department of Payment and Settlement Systems",
                "https://www.rbi.org.in/Scripts/NotificationUser.aspx?Id=11667&Mode=0", 11667L), rra.get(1));
        // RBI writes "October 20, 2011." with a full stop.
        assertEquals(LocalDate.of(2011, 10, 20), rra.get(3).date());
        assertEquals("Financial Markets Regulation Department", rra.get(3).department());
    }

    @Test
    void regulationRowsKeepRbisNumberTitleDateAndLink() throws IOException {
        List<WithdrawnCircular> dor = section(REGULATION);

        assertEquals(new WithdrawnCircular(REGULATION, 1, "DOR.CRE.REC.402/07-01-001/2025-26",
                "Reserve Bank of India (Commercial Banks – Credit Facilities) Amendment Directions, 2026", LocalDate.of(2026, 2, 13),
                null, "https://www.rbi.org.in/Scripts/NotificationUser.aspx?Id=13297&Mode=0", 13297L), dor.get(0));
        // The same number twice, on two dates and to two pages: both rows stay.
        assertEquals("RBI/DOR/2025-26/269", dor.get(1).refNo());
        assertEquals("RBI/DOR/2025-26/269", dor.get(2).refNo());
        assertEquals(LocalDate.of(2025, 12, 4), dor.get(1).date());
        assertEquals(13037L, dor.get(2).linkId());
        // A Master Direction link with a fragment, and "(Updated as on 01-04-2025)" kept in the title.
        assertEquals(new WithdrawnCircular(REGULATION, 53, "DOR.ACC.REC.No.46/21.04.018/2021-22",
                "Master Direction on Financial Statements - Presentation and Disclosures (Updated as on 01-04-2025)", LocalDate.of(2025, 4, 1),
                null, "https://www.rbi.org.in/Scripts/BS_ViewMasDirections.aspx?id=12158#MC", 12158L), dor.get(4));
    }

    @Test
    void supervisionRowsMayHaveNoLink() throws IOException {
        List<WithdrawnCircular> dos = section(SUPERVISION);

        assertEquals(new WithdrawnCircular(SUPERVISION, 1, "DoS.CO.PPG.SEC.1/11.01.005/2026-27",
                "Fair Practices Code for Lenders - Charging of Interest", LocalDate.of(2026, 5, 21), null, null, null), dos.get(0));
        assertEquals(38, dos.get(2).serial());
        assertNull(dos.get(2).url());
        assertEquals("Notification No.DNBS(PD)278/PCGM.(KKV)-2014", dos.get(3).refNo());
        assertEquals(9255L, dos.get(3).linkId());
        // RBI's own cut title is kept as it is.
        assertTrue(dos.get(4).title().endsWith("(Reserve Bank) Guidelines, 200…"));
        assertEquals(1874L, dos.get(4).linkId());
    }

    @Test
    void columnsAreFoundByHeaderAndSectionsByShapeWithoutAHeading() {
        String html = """
                <table><tr><td>Date</td><td>Circular Number</td><td>S No.</td><td>Subject</td></tr>
                <tr><td>March 4, 2015</td><td><a href="/Scripts/NotificationUser.aspx?Id=9598&amp;Mode=0">DBS.CO.PPD.10946/11.01.005/2014-15</a></td>
                    <td>61.</td><td>Compliance  function&nbsp;in
                    banks</td></tr>
                <tr><td colspan="4">&nbsp;</td></tr></table>
                <table><tr><th>Date</th><th>Subject</th><th>Department</th></tr>
                <tr><td>June 4, 2015</td><td>Submission of Long Form Audit Report (LFAR) by Concurrent Auditors</td><td>Department of Supervision</td></tr></table>""";

        List<WithdrawnCircular> rows = WithdrawnListParser.parse(html, PAGE);

        assertEquals(List.of(
                new WithdrawnCircular(SUPERVISION, 61, "DBS.CO.PPD.10946/11.01.005/2014-15", "Compliance function in banks",
                        LocalDate.of(2015, 3, 4), null, "https://www.rbi.org.in/Scripts/NotificationUser.aspx?Id=9598&Mode=0", 9598L),
                new WithdrawnCircular(RRA_2_0, 1, null, "Submission of Long Form Audit Report (LFAR) by Concurrent Auditors",
                        LocalDate.of(2015, 6, 4), "Department of Supervision", null, null)), rows);
    }

    @Test
    void tablesThatAreNotTheListAreIgnored() {
        String html = """
                <h3>Circulars Withdrawn by the Department of Regulation</h3>
                <table><tr><td>Home</td><td>Notifications</td></tr></table>
                <table><tr><td><table><tr><th>S No.</th><th>Circular Number</th><th>Circular Name/Title</th><th>Date</th></tr>
                  <tr><td>2.</td><td>DOR.CRE.REC.403/07-03-001/2025-26</td><td>Reserve Bank of India (Commercial Banks - Concentration Risk Management) Amendment Directions, 2026</td><td>February 13, 2026</td></tr>
                </table></td></tr></table>""";

        List<WithdrawnCircular> rows = WithdrawnListParser.parse(html, PAGE);

        assertEquals(1, rows.size(), "the layout table around the list is not read as a second list");
        assertEquals(REGULATION, rows.get(0).section());
        assertEquals(2, rows.get(0).serial());
        assertTrue(WithdrawnListParser.parse("<p>Page not found</p>", PAGE).isEmpty());
    }

    @Test
    void headingsNameTheirSection() {
        assertEquals(RRA_2_0, WithdrawnListSection.fromHeading("CIRCULARS WITHDRAWN AS PER RECOMMENDATIONS OF RRA 2.0").orElseThrow());
        assertEquals(SUPERVISION, WithdrawnListSection.fromHeading("Circulars Withdrawn by the Department of Supervision").orElseThrow());
        assertTrue(WithdrawnListSection.fromHeading("Circulars Withdrawn").isEmpty());
        assertNull(WithdrawnListParser.linkId("https://www.rbi.org.in/Scripts/BS_PressReleaseDisplay.aspx"));
    }

    private static List<WithdrawnCircular> section(WithdrawnListSection s) throws IOException {
        return WithdrawnListParser.parse(fixture(), PAGE).stream().filter(r -> r.section() == s).toList();
    }

    static String fixture() throws IOException {
        try (InputStream in = WithdrawnListParserTest.class.getResourceAsStream("/rbi/withdrawn-circulars-part.html")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
