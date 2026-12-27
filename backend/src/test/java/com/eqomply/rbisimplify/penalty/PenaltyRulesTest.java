package com.eqomply.rbisimplify.penalty;

import com.eqomply.rbisimplify.penalty.PenaltyDtos.*;
import com.eqomply.rbisimplify.penalty.PenaltyThemes.Duty;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** U10: our mapping of who was fined, the themes, the sample size wording and the "What the text says" notes. */
class PenaltyRulesTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', value = {
            // the eight penalties loaded today (RBI press releases, 2026)
            "Fusion Finance Limited|NBFC",
            "Hinduja Leyland Finance Limited|NBFC",
            "Muthoot Finance Limited|NBFC",
            "Muthoot Vehicle and Asset Finance Limited|NBFC",
            "Five Star Business Finance Limited|NBFC",
            "IIFL Samasta Finance Limited|NBFC",
            "IIFL Finance Limited|NBFC",
            "Manappuram Finance Limited|NBFC",
            // names from RBI's other penalty press releases read for the statutory sections
            "Shri Vijay Mahantesh Co-operative Bank Limited, Hungund, Karnataka|COOP_BANK",
            "Sarvodaya Commercial Co-operative Bank Ltd., Mehsana, Gujarat|COOP_BANK",
            "Mahila Co-operative Bank Ltd., Bangalore, Karnataka|COOP_BANK",
            "The Kodagu District Co-operative Central Bank Ltd.|COOP_BANK",
            "The Kurla Nagarik Sahakari Bank Ltd.|COOP_BANK",
            "Housing and Urban Development Corporation Limited|OTHER",
            "Obopay Mobile Technology India Private Limited|OTHER",
            // shapes of names
            "HDFC Bank Limited|BANK",
            "Bank of Baroda|BANK",
            "Ujjivan Small Finance Bank Limited|BANK",
            "Paytm Payments Bank Limited|BANK",
            "Karnataka Gramin Bank|RRB",
            "Bajaj Housing Finance Limited|HFC",
            "LIC Housing Finance Limited|HFC",
            "Bajaj Finance Limited|NBFC",
            "Sundaram Finance Limited|NBFC",
            "Tata Capital Limited|NBFC",
            "Cholamandalam Investment and Finance Company Limited|NBFC",
            "Shriram Finserv Limited|NBFC",
            "PhonePe Payments Private Limited|PSO",
            "XYZ Co-operative Credit Society Ltd.|OTHER",
            "Pine Labs Private Limited|OTHER"})
    void theGroupComesFromKeywordsInTheName(String name, EntityGroup expected) {
        assertEquals(expected, EntityGroup.of(name));
    }

    @Test
    void groupsCoverOurEntityTypesAndAnUnknownGroupIsAPlainError() {
        assertEquals(List.of("SCB", "SFB", "PB", "LAB"), EntityGroup.BANK.entityTypes());
        assertEquals(List.of("UCB", "RCB"), EntityGroup.COOP_BANK.entityTypes());
        assertEquals(EntityGroup.OTHER, EntityGroup.of(null));
        assertEquals(EntityGroup.HFC, EntityGroup.parse("HFC"));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> EntityGroup.parse("Banks"));
        assertEquals("entityGroup must be one of: BANK, COOP_BANK, RRB, NBFC, HFC, PSO, OTHER.", e.getMessage());
    }

    @ParameterizedTest(name = "{1}: {0}")
    @CsvSource(delimiter = '|', value = {
            // real AI notes (the most common wordings among 1,309 notes, 26 Dec 2026)
            "These directions are issued under Section 35A of the Banking Regulation Act, 1949, so failing to follow them can lead to action by RBI under that Act.|DIRECTION_POWER",
            "This direction does not set out its own penalties. It is issued under Sections 21 and 35A of the Banking Regulation Act, 1949, so failing to follow it can lead to action by RBI under that Act.|DIRECTION_POWER",
            "These directions are issued under section 45L of the RBI Act, 1934, so failing to follow them can lead to action under that Act. They do not set out a separate penalty.|DIRECTION_POWER",
            "RBI issued these Directions under Section 35A read with Section 56 of the Banking Regulation Act, 1949, so a breach can attract penalties under that Act.|DIRECTION_POWER",
            "The Reserve Bank issues these Directions under Sections 21 and 35A read with Section 56 of the Banking Regulation Act, 1949, so breaches can draw penalties under that Act.|DIRECTION_POWER",
            "These directions are issued under section 10(2) read with section 18 of the Payment and Settlement Systems Act, 2007, so failing to follow them can lead to action under that Act.|DIRECTION_POWER",
            "Not filing Form A, or filing it late, attracts penalties under Section 42(3) of the RBI Act.|CONSEQUENCE",
            "An SLR shortfall on any day brings penal interest under Section 24 of the Banking Regulation Act, and a late SLR return attracts Section 46(4) of that Act.|CONSEQUENCE",
            "Under Section 20A of the Banking Regulation Act, a debt due from a director cannot be remitted without RBI's prior approval, and any remission made in breach of this is void.|CONSEQUENCE",
            "A bank that issues an unsolicited card and bills for it must reverse the charges and pay a penalty of twice their value.|CONSEQUENCE",
            "Delay in closing a card costs ₹500 a day until it is closed.|CONSEQUENCE"})
    void notesThatOnlyNameTheSectionsTheDirectionsAreMadeUnderAreKeptApart(String text, PenaltyNoteKind expected) {
        assertEquals(expected, PenaltyNoteKind.of(text));
    }

    @Test
    void theSampleIsWordedWithItsSizeAndSaysWhenItIsTooSmall() {
        assertEquals("8 penalties loaded for NBFCs; too few to read a trend", PenaltyListing.sampleNote(8, EntityGroup.NBFC));
        assertEquals("1 penalty loaded for co-operative banks; too few to read a trend", PenaltyListing.sampleNote(1, EntityGroup.COOP_BANK));
        assertEquals("0 penalties loaded; too few to read a trend", PenaltyListing.sampleNote(0, null));
        assertEquals("20 penalties loaded for banks", PenaltyListing.sampleNote(20, EntityGroup.BANK));
    }

    @Test
    void themesAreTheDocumentAndTheDutyTypesOfDutiesCitingThePenaltysParagraph() {
        List<Duty> duties = List.of(new Duty("41", "records"), new Duty("12, 41", "process"), new Duty("41(2)", "prohibition"), new Duty("5(1)", "policy"),
                new Duty("41(1)", "records"), new Duty("53", null));
        assertEquals(List.of(new ThemeRef("doc:kyc", "KYC Directions"), new ThemeRef("duty:process", "Process"),
                        new ThemeRef("duty:records", "Records")),
                PenaltyThemes.of("kyc", "KYC Directions", "41(1)", duties));
        assertEquals(List.of(new ThemeRef("doc:kyc", "KYC Directions")), PenaltyThemes.of("kyc", "KYC Directions", null, duties),
                "no paragraph: every duty would count, so only the document");
        assertEquals(List.of(), PenaltyThemes.of(null, null, "41", duties));
    }

    static Row row(String code, String group, List<ThemeRef> themes) {
        return new Row(code, LocalDate.of(2026, 1, 1), null, null, code, null, null, null, null, null, null, List.of(),
                group, EntityGroup.valueOf(group).label(), themes, null, List.of());
    }

    @Test
    void theListingFiltersByGroupAndThemeAndCountsOverEverythingLoaded() {
        ThemeRef kyc = new ThemeRef("doc:kyc", "KYC Directions");
        ThemeRef records = new ThemeRef("duty:records", "Records");
        ThemeRef gov = new ThemeRef("doc:gov", "Governance Directions");
        List<PenaltyListing.Entry> all = List.of(
                new PenaltyListing.Entry(row("p1", "NBFC", List.of(kyc, records)), EntityGroup.NBFC),
                new PenaltyListing.Entry(row("p2", "NBFC", List.of(kyc)), EntityGroup.NBFC),
                new PenaltyListing.Entry(row("p3", "COOP_BANK", List.of(gov)), EntityGroup.COOP_BANK));
        Power nbfc = new Power("Reserve Bank of India Act, 1934", "Section 58G(1)(b) read with Section 58B(5)(aa)", "x",
                "https://rbi.org.in/Scripts/PublicationsView.aspx?id=6449", LocalDate.of(2026, 12, 26));
        Map<EntityGroup, List<Power>> powers = Map.of(EntityGroup.NBFC, List.of(nbfc));

        Result none = PenaltyListing.of(all, powers, null, null);
        assertEquals(3, none.total());
        assertEquals(3, none.shown());
        assertEquals(List.of(), none.powers(), "no section without a group");
        assertEquals("3 penalties loaded; too few to read a trend", none.sampleNote());
        assertEquals(List.of("BANK", "COOP_BANK", "RRB", "NBFC", "HFC", "PSO", "OTHER"), none.groups().stream().map(Group::code).toList());
        assertEquals(2, none.groups().get(3).count());
        assertEquals(List.of(nbfc), none.groups().get(3).powers());
        assertEquals(List.of(new Theme("doc:kyc", "KYC Directions", "document", 2), new Theme("doc:gov", "Governance Directions", "document", 1),
                new Theme("duty:records", "Records", "duty_type", 1)), none.themes());

        Result nbfcs = PenaltyListing.of(all, powers, EntityGroup.NBFC, null);
        assertEquals(List.of("p1", "p2"), nbfcs.rows().stream().map(Row::code).toList());
        assertEquals(List.of(nbfc), nbfcs.powers());
        assertTrue(nbfcs.tooFewForTrend());
        assertEquals("2 penalties loaded for NBFCs; too few to read a trend", nbfcs.sampleNote());

        Result recordsOnly = PenaltyListing.of(all, powers, EntityGroup.NBFC, "duty:records");
        assertEquals(List.of("p1"), recordsOnly.rows().stream().map(Row::code).toList());
        assertEquals(3, recordsOnly.total());
        assertEquals(List.of(), PenaltyListing.of(all, powers, EntityGroup.COOP_BANK, null).powers(), "none verified for it");
        assertEquals(0, PenaltyListing.of(all, powers, null, "doc:nothing").shown());
    }
}
