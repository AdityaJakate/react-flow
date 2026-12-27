package com.eqomply.rbisimplify.impact;

import com.eqomply.rbisimplify.document.DtoMapper;
import com.eqomply.rbisimplify.document.Dtos.DocumentSummary;
import com.eqomply.rbisimplify.document.ViewService;
import com.eqomply.rbisimplify.entitytype.CoverageService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.*;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** PR2 on a fresh install (every migration and the seed pack) on 26 Dec 2026: profile questions, match, A9 dates, impact notes. */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class ImpactNoteIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final LocalDate TODAY = LocalDate.of(2026, 12, 26);
    static final String MF_DISTRIBUTOR = "{\"entityType\":\"NBFC\",\"layer\":\"Middle Layer\",\"nbfcType\":\"ICC\",\"activities\":[\"mfDistribution\"]}";

    @TestConfiguration
    static class FixedDay {
        @Bean @Primary
        Clock fixedClock() {
            return Clock.fixed(TODAY.atTime(12, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant(), ZoneId.of("Asia/Kolkata"));
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ViewService views;
    @Autowired CoverageService coverage;

    @Test
    void metaCarriesTheNewActivitiesAndCoverage() throws Exception {
        mvc.perform(get("/api/meta")).andExpect(status().isOk())
                .andExpect(jsonPath("$.rbiTextReadOn").doesNotExist())
                .andExpect(jsonPath("$.entityTypes[?(@.code == 'NBFC')].coverage").value("edited"))
                .andExpect(jsonPath("$.entityTypes[?(@.code == 'SCB')].coverage").value("ai_only"))
                .andExpect(jsonPath("$.entityTypes[?(@.code == 'NBFC')].attributeSchema.fields[?(@.key == 'activities')].help")
                        .value("Leave out anything you're not sure of."))
                .andExpect(jsonPath("$.entityTypes[?(@.code == 'NBFC')].attributeSchema.fields[?(@.key == 'activities')].options[*].value")
                        .value(contains("securitisation", "insuranceDistribution", "mfDistribution", "projectFinance", "holdsSnfa",
                                "goldLoan", "coLending", "digitalLending", "msme", "microfinance", "adFfmc", "outsourcing",
                                "residualDeposits", "cicRegistered", "listedDebt")));
        assertEquals(0, jdbc.queryForObject("select count(*) from document where action_label = 'Not for you'", Integer.class));
        assertEquals(0, coverage.refresh(), "start-up already brought coverage up to date");
    }

    @Test
    void coverageFollowsTheDocuments() {
        jdbc.update("update document set published = false where applicability::text like '%\"CRIC\"%'");
        try {
            assertEquals(1, coverage.refresh());
            assertEquals("none", jdbc.queryForObject("select coverage from entity_type where code = 'CRIC'", String.class));
        } finally {
            jdbc.update("update document set published = true where applicability::text like '%\"CRIC\"%'");
            coverage.refresh();
        }
        assertEquals("ai_only", jdbc.queryForObject("select coverage from entity_type where code = 'CRIC'", String.class));
    }

    @Test
    void textReadDatesAreShownInIndiaTime() throws Exception {
        jdbc.update("update document set text_fetched_at = timestamptz '2026-12-21 20:00:00+00' where code = 'gov'");
        try {
            mvc.perform(get("/api/meta")).andExpect(jsonPath("$.rbiTextReadOn").value("2026-12-22"));
            mvc.perform(get("/api/documents/gov")).andExpect(jsonPath("$.textReadOn").value("2026-12-22"));
            mvc.perform(get("/api/documents/gov/impact")).andExpect(jsonPath("$.textReadOn").value("2026-12-22"));
            mvc.perform(get("/api/documents/rbc")).andExpect(jsonPath("$.textReadOn").doesNotExist());
        } finally {
            jdbc.update("update document set text_fetched_at = null where code = 'gov'");
        }
    }

    @Test
    void documentsSayHowTheyMatchAndWhy() {
        Map<String, DocumentSummary> docs = views.view(Map.of("entityType", "NBFC", "layer", "Middle Layer", "nbfcType", "ICC",
                "activities", List.of("mfDistribution"))).documents().stream()
                .collect(java.util.stream.Collectors.toMap(DocumentSummary::code, d -> d));
        DocumentSummary ufsA2 = docs.get("ufsA2");
        assertEquals("partly", ufsA2.match(), "its insurance obligation needs insurance distribution");
        assertTrue(ufsA2.applies());
        assertTrue(ufsA2.matchReasons().stream().anyMatch(r -> !r.met() && r.scope().equals("obligation")
                && r.ruleNeeds().equals("Includes: Distribute insurance") && r.yourAnswer().equals("Distribute mutual funds")));
        assertEquals("applies", docs.get("gov").match());
        DocumentSummary secA = docs.get("secA");
        assertEquals("not_matched", secA.match());
        assertFalse(secA.applies());
        assertEquals("What you do", secA.matchReasons().get(0).question());
        assertEquals("Includes: Securitise loans", secA.matchReasons().get(0).ruleNeeds());

        jdbc.update("update document set not_reason = null where code = 'md-13729'");
        try {
            DocumentSummary bankOnly = views.view(Map.of("entityType", "NBFC")).documents().stream()
                    .filter(d -> d.code().equals("md-13729")).findFirst().orElseThrow();
            assertEquals(DtoMapper.NOT_MATCHED_REASON, bankOnly.reason());
            assertEquals("Commercial bank", bankOnly.matchReasons().get(0).ruleNeeds());
            assertEquals("Non-banking financial company (NBFC)", bankOnly.matchReasons().get(0).yourAnswer());
        } finally {
            jdbc.update("update document set not_reason = 'RBI lists this for Commercial bank only.' where code = 'md-13729'");
        }

        DocumentSummary noProfile = views.view(Map.of()).documents().get(0);
        assertNull(noProfile.match());
        assertNull(noProfile.matchReasons());
    }

    @Test
    void impactNoteOfAnAmendmentWithAComparison() throws Exception {
        mvc.perform(get("/api/documents/ufsA2/impact").param("profile", MF_DISTRIBUTOR)).andExpect(status().isOk())
                .andExpect(jsonPath("$.document.code").value("ufsA2"))
                .andExpect(jsonPath("$.document.match").value("partly"))
                .andExpect(jsonPath("$.department").value("Department of Regulation"))
                .andExpect(jsonPath("$.departmentCode").value("DOR"))
                .andExpect(jsonPath("$.amends[0].document.code").value("ufs"))
                .andExpect(jsonPath("$.amends[0].relation").value("Changes"))
                .andExpect(jsonPath("$.amends[0].paragraphs").value(hasItems("32", "50")))
                .andExpect(jsonPath("$.effectiveDates.effectiveOn").value("2027-01-01"))
                .andExpect(jsonPath("$.applies").value("partly"))
                .andExpect(jsonPath("$.answersUsed[*].attr").value(contains("entityType", "activities")))
                .andExpect(jsonPath("$.answersUsed[1].answer").value("Distribute mutual funds"))
                .andExpect(jsonPath("$.textChanges.reason").doesNotExist())
                .andExpect(jsonPath("$.textChanges.comparisons[0].document.code").value("ufs"))
                .andExpect(jsonPath("$.textChanges.comparisons[0].sourceTag.kind").value("REVIEWED"))
                .andExpect(jsonPath("$.textChanges.comparisons[0].rows[?(@.para == '32')].oldText")
                        .value(hasItem(startsWith("Insurance agency on a fee basis"))))
                .andExpect(jsonPath("$.textChanges.comparisons[0].rows[?(@.para == '32')].attributed").value(true))
                .andExpect(jsonPath("$.obligations.added[*].obligation.code").value(hasItem("o6")))
                .andExpect(jsonPath("$.obligations.added[?(@.obligation.code == 'o6')].appliesToYou").value(false))
                .andExpect(jsonPath("$.obligations.added[0].obligation.due.kind").exists())
                .andExpect(jsonPath("$.boardApproval.tag.kind").value("OUR_MAPPING"))
                .andExpect(jsonPath("$.reportingToRbi.tag.kind").value("OUR_MAPPING"))
                .andExpect(jsonPath("$.generatedOn").value("2026-12-26"))
                .andExpect(jsonPath("$.disclaimer").value("Draft, not a compliance determination."));
    }

    @Test
    void rowsOfASharedComparisonGoToTheAmendmentThatNamesThem() throws Exception {
        mvc.perform(get("/api/documents/rbcA2/impact")).andExpect(status().isOk())
                .andExpect(jsonPath("$.amends[0].document.code").value("rbc"))
                .andExpect(jsonPath("$.amends[0].paragraphs").value(contains("101A to 101ZA")))
                .andExpect(jsonPath("$.textChanges.comparisons[0].rows[*].para").value(not(hasItem("100A to 100AB"))))
                .andExpect(jsonPath("$.textChanges.comparisons[0].rows[?(@.para == '6')].attributed").value(false))
                .andExpect(jsonPath("$.boardApproval.found").value(true))
                .andExpect(jsonPath("$.boardApproval.basis[0].code").value("o2"))
                .andExpect(jsonPath("$.applies").doesNotExist())
                .andExpect(jsonPath("$.matchReasons").isEmpty());
        mvc.perform(get("/api/documents/rbcA3/impact"))
                .andExpect(jsonPath("$.amends[0].paragraphs").value(contains("100A to 100AB", "26, 27, 89 to 100")));
    }

    @Test
    void impactNoteOfAnAiOnlyNotification() throws Exception {
        mvc.perform(get("/api/documents/nt-13796/impact").param("profile", "{\"entityType\":\"SFB\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.applies").value("yes"))
                .andExpect(jsonPath("$.answersUsed[0].answer").value("Small finance bank"))
                .andExpect(jsonPath("$.amends[0].document.code").value("md-13129"))
                .andExpect(jsonPath("$.amends[0].paragraphs").isEmpty())
                .andExpect(jsonPath("$.textChanges.comparisons").isEmpty())
                .andExpect(jsonPath("$.textChanges.reason").value("No earlier text stored to compare"))
                .andExpect(jsonPath("$.obligations.added").isNotEmpty())
                .andExpect(jsonPath("$.obligations.added[0].obligation.sourceTag.kind").value("AI_UNCHECKED"))
                .andExpect(jsonPath("$.boardApproval.basis[0].sourceTag.kind").value("AI_UNCHECKED"))
                .andExpect(jsonPath("$.aiParts").value(true))
                .andExpect(jsonPath("$.summaryKind").value("ai"))
                .andExpect(jsonPath("$.department").doesNotExist());
    }

    @Test
    void unknownDocumentsAreNotFound() throws Exception {
        mvc.perform(get("/api/documents/no-such-code/impact")).andExpect(status().isNotFound());
    }
}
