package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FactCheckTest {
    static final String FRAUD = "Banks shall report frauds involving amounts of Rs. 1 crore and above to the Central Fraud Registry "
            + "within fourteen days from the date of detection, as laid down in paragraph 8(i) and under section 35A of the "
            + "Banking Regulation Act, 1949.";

    @Test
    void everyFigureInTheLineIsInRbisText() {
        FactCheck.Result r = FactCheck.check(List.of("Report frauds of ₹1 crore or more within 14 days",
                "Under section 35A, frauds of ₹100 lakh and above go to the CFR within 14 days, see paragraph 8(i)."), FRAUD, List.of("8"));
        assertEquals(FactCheck.Status.MATCH, r.status(), r.missing().toString());
        assertTrue(r.passed());
    }

    @Test
    void aWrongFigureIsListedAsTheLineWritesIt() {
        FactCheck.Result r = FactCheck.check(List.of("Report frauds of ₹5 crore or more within 21 days"), FRAUD, List.of());
        assertEquals(FactCheck.Status.MISMATCH, r.status());
        assertEquals(List.of("₹5 crore", "21 days"), r.missing());
        assertFalse(r.passed());
    }

    @Test
    void percentagesDatesAndKindsOfDays() {
        String crr = "Every bank shall maintain CRR at 4 per cent of its NDTL with effect from March 31, 2027, and report it within 7 working days.";
        assertEquals(FactCheck.Status.MATCH, FactCheck.check("Keep CRR at 4% from 31 March 2027, reporting in 7 working days", crr).status());
        assertEquals(FactCheck.Status.MATCH, FactCheck.check("Keep CRR at 4% from 31.03.2027", crr).status());
        assertEquals(List.of("4.5%"), FactCheck.check("Keep CRR at 4.5%", crr).missing());
        assertEquals(List.of("April 1, 2027"), FactCheck.check("Keep CRR from April 1, 2027", crr).missing());
        assertEquals(List.of("7 days"), FactCheck.check("Report it within 7 days", crr).missing(), "working days are not days");
    }

    @Test
    void sectionsAndParagraphsMustBeTheOnesCited() {
        String text = "In terms of section 45L of the RBI Act, NBFCs shall comply with paragraph 12.";
        assertEquals(FactCheck.Status.MATCH, FactCheck.check("Comply with paragraph 12 under section 45L", text).status());
        assertEquals(List.of("section 45"), FactCheck.check(List.of("Registered under section 45"), text, List.of()).missing(),
                "a section is compared whole: 45 is not 45L");
        assertEquals(List.of("paragraph 14"), FactCheck.check(List.of("See paragraph 14"), text, List.of("12")).missing());
        assertEquals(FactCheck.Status.MATCH, FactCheck.check(List.of("Paragraph 5 says so"), text, List.of("5")).status(),
                "the line may name the paragraph it cites");
    }

    @Test
    void numberWordsAndIndianAmounts() {
        String text = "The minimum ticket size for issuance of securitisation notes shall be ₹1,00,00,000 for a period of thirty days.";
        assertEquals(FactCheck.Status.MATCH, FactCheck.check("Minimum ticket size ₹1 crore for 30 days", text).status());
        assertEquals(FactCheck.Status.MATCH, FactCheck.check("Minimum ticket size Rs.100 lakh", text).status());
    }

    @Test
    void aLineWithNoFiguresPassesAndNoTextCantBeChecked() {
        assertEquals(FactCheck.Status.MATCH, FactCheck.check("Keep records of every transaction", FRAUD).status());
        FactCheck.Result none = FactCheck.check("Report within 14 days", null);
        assertEquals(FactCheck.Status.NO_SOURCE, none.status());
        assertNull(none.passed());
    }

    @Test
    void aBareNumberMustBeWrittenSomewhere() {
        String text = "Deals through any one broker shall not exceed 5 per cent of the total transactions in a year, for FY 2026-27.";
        assertEquals(FactCheck.Status.MATCH, FactCheck.check("Limit each broker to 5% of deals in 2026-27", text).status());
        assertEquals(List.of("10"), FactCheck.check("Use at most 10 brokers", text).missing());
    }
}
