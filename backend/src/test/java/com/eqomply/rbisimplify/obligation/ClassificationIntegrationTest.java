package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.ai.AiResult;
import com.eqomply.rbisimplify.ai.AiSimplifyService;
import com.eqomply.rbisimplify.ai.Simplifier;
import com.eqomply.rbisimplify.document.DocumentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * PR3 on a fresh install (every migration, the seed pack and the start-up backfills) on 26 Dec 2026: duty types and
 * functions in place of priority, penalised themes, editors' sorting, paragraph change notices and the new dates.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class ClassificationIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final LocalDate TODAY = LocalDate.of(2026, 12, 26);

    @TestConfiguration
    static class FixedDay {
        @Bean @Primary
        Clock fixedClock() {
            return Clock.fixed(TODAY.atTime(12, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant(), ZoneId.of("Asia/Kolkata"));
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ClassificationBackfill backfill;
    @Autowired ObligationRepository obligations;
    @Autowired DocumentRepository documents;
    @Autowired AiSimplifyService ai;
    @Autowired TransactionTemplate tx;

    @Test
    void everyObligationIsSortedAtStartUpAndPriorityIsGoneFromTheApi() throws Exception {
        assertEquals(0, jdbc.queryForObject("select count(*) from obligation where classified_by is null or duty_type is null", Integer.class));
        mvc.perform(get("/api/view")).andExpect(status().isOk())
                .andExpect(jsonPath("$.obligations[0].priority").doesNotExist())
                .andExpect(jsonPath("$.obligations[0].dutyType").exists())
                .andExpect(jsonPath("$.obligations[0].functions").isArray())
                .andExpect(jsonPath("$.obligations[0].penalisedTheme").isBoolean())
                .andExpect(jsonPath("$.obligations[?(@.code == 'o10')].dutyType").value("return"))
                .andExpect(jsonPath("$.obligations[?(@.code == 'o10')].functions[0]").value("ops"))
                .andExpect(jsonPath("$.obligations[?(@.code == 'o10')].classifiedBy").value("rules"))
                .andExpect(jsonPath("$.obligations[?(@.code == 'o15')].functions[0]").value("cco"));

        backfill.runNow(); // settles rows another test's AI reading added
        ClassificationBackfill.Report again = backfill.runNow();
        assertEquals(0, again.classified(), "sorted rows are left alone");
        assertEquals(0, again.penalisedSet() + again.penalisedCleared(), "nothing changed, so nothing is written");
    }

    @Test
    void obligationsOnAPenalisedThemeAreMarked() {
        backfill.runNow(); // settles rows another test's AI reading added
        // kyc has a penalty that names no paragraph, so every kyc duty is on a penalised theme.
        assertTrue(penalised("o7") && penalised("o8") && penalised("o11"));
        assertTrue(penalised("o12"), "rbc's penalty was under paragraph 22, which o12 cites");
        assertFalse(penalised("o13"), "o13 cites rbc paragraph 29(1), not a penalised one");
        assertFalse(penalised("o16"), "no penalty under iracp");

        jdbc.update("update penalty set document_id = (select id from document where code = 'iracp'), para = '51' where code = "
                + "(select code from penalty where para = '22')");
        try {
            ClassificationBackfill.Report r = backfill.runNow();
            assertTrue(penalised("o16"), "51(1) is on the theme of a penalty under paragraph 51");
            assertFalse(penalised("o12"), "the mark goes when the penalty does");
            assertEquals(1, r.penalisedSet());
            assertEquals(1, r.penalisedCleared());
        } finally {
            jdbc.update("update penalty set document_id = (select id from document where code = 'rbc'), para = '22' where para = '51'");
            backfill.runNow();
        }
    }

    @Test
    void anEditorSortsAnObligationAndTheAiKeepsIt() throws Exception {
        mvc.perform(classify("o8", "{\"dutyType\": \"return\", \"functions\": [\"principal_officer\", \"board\", \"board\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dutyType").value("return"))
                .andExpect(jsonPath("$.functions").value(contains("board", "principal_officer")))
                .andExpect(jsonPath("$.classifiedBy").value("editor"))
                .andExpect(jsonPath("$.penalisedTheme").value(true));
        mvc.perform(get("/api/view")).andExpect(jsonPath("$.obligations[?(@.code == 'o8')].classifiedBy").value("editor"));
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_log where action = 'classify' and entity_id = 'o8' "
                + "and actor = 'editor1'", Integer.class));
        String fields = jdbc.queryForObject("select c.detail -> 'fields' ->> 'dutyType' from obligation_change c join obligation o "
                + "on o.id = c.obligation_id where o.code = 'o8' and c.kind = 'changed' and c.actor = 'editor1'", String.class);
        assertTrue(fields.contains("\"new\": \"return\""), fields);

        mvc.perform(classify("o8", "{\"dutyType\": \"return\", \"functions\": [\"board\", \"principal_officer\"]}")).andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("select count(*) from obligation_change c join obligation o on o.id = c.obligation_id "
                + "where o.code = 'o8' and c.kind = 'changed'", Integer.class), "the same sorting again changes nothing");

        mvc.perform(classify("o8", "{\"dutyType\": \"urgent\"}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(startsWith("Duty type must be one of: policy")));
        mvc.perform(classify("o8", "{\"dutyType\": \"policy\", \"functions\": [\"cfo\"]}")).andExpect(status().isBadRequest());
        mvc.perform(classify("o8", "{\"functions\": []}")).andExpect(status().isBadRequest());
        mvc.perform(classify("nope", "{\"dutyType\": \"policy\"}")).andExpect(status().isNotFound());
        mvc.perform(put("/api/admin/obligations/o8/classification").with(user("editor1"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"dutyType\": \"policy\"}")).andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/obligations/o8/classification").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"dutyType\": \"policy\"}")).andExpect(status().is4xxClientError());

        AiResult reading = new AiResult(List.of("A summary."), "", List.of(
                new AiResult.Duty("Report suspicious transactions to FIU-IND", "Plain.", List.of("53"), "", "return", List.of("principal_officer")),
                new AiResult.Duty("Ask existing customers for PAN or Form 60", "Plain.", List.of("43"), "", "urgent", List.of())), List.of());
        tx.executeWithoutResult(s -> ai.store(documents.findByCode("kyc").orElseThrow(), new Simplifier.Answer(reading, "Done", "m", 1, 1)));
        Obligation report = aiObligation("Report suspicious transactions to FIU-IND");
        assertEquals(ClassifiedBy.AI, report.classifiedBy);
        assertEquals(List.of("principal_officer"), report.functions);
        Obligation pan = aiObligation("Ask existing customers for PAN or Form 60");
        assertEquals(ClassifiedBy.RULES, pan.classifiedBy, "an unknown AI duty type falls back to our rules");

        mvc.perform(classify(report.code, "{\"dutyType\": \"records\", \"functions\": [\"ops\"]}")).andExpect(status().isOk());
        tx.executeWithoutResult(s -> ai.store(documents.findByCode("kyc").orElseThrow(), new Simplifier.Answer(reading, "Done", "m", 1, 1)));
        Obligation kept = obligations.findByCode(report.code).orElseThrow();
        assertEquals(ClassifiedBy.EDITOR, kept.classifiedBy, "a new AI reading keeps an editor's sorting");
        assertEquals(DutyType.RECORDS, kept.dutyType);
    }

    @Test
    void paragraphsCarryTheirChangeNotices() throws Exception {
        mvc.perform(get("/api/documents/rbc")).andExpect(status().isOk())
                .andExpect(jsonPath("$.chapters[*].paragraphs[?(@.no == '101A')].notices[0].documentCode").value("rbcA2"))
                .andExpect(jsonPath("$.chapters[*].paragraphs[?(@.no == '101A')].notices[0].kind").value("Inserted"))
                .andExpect(jsonPath("$.chapters[*].paragraphs[?(@.no == '101A')].notices[0].effectiveOn").value("2027-01-01"))
                .andExpect(jsonPath("$.chapters[*].paragraphs[?(@.no == '101A')].notices[0].statusKind").value("IN_FORCE_FROM"))
                .andExpect(jsonPath("$.chapters[*].paragraphs[?(@.no == '100D')].notices[0].documentCode").value("rbcA3"))
                .andExpect(jsonPath("$.chapters[*].paragraphs[?(@.no == '3')].notices").value(empty()));
        mvc.perform(get("/api/documents/sec"))
                .andExpect(jsonPath("$.chapters[*].paragraphs[?(@.no == '26')].notices[0].kind").value("Changed"))
                .andExpect(jsonPath("$.chapters[*].paragraphs[?(@.no == '5(3)')].notices").value(empty()));
    }

    @Test
    void documentsSayWhenTheyWereAddedAndWhenDraftCommentsAreDue() throws Exception {
        mvc.perform(get("/api/view"))
                .andExpect(jsonPath("$.documents[?(@.code == 'shareDraft')].commentBy").value("2026-12-31"))
                .andExpect(jsonPath("$.documents[?(@.code == 'rbcA2')].commentBy").value(empty()))
                .andExpect(jsonPath("$.documents[?(@.code == 'rbcA2')].deadline.on").value("2027-01-01"))
                .andExpect(jsonPath("$.documents[?(@.code == 'rbc')].addedAt").value(hasSize(1)));
    }

    private MockHttpServletRequestBuilder classify(String code, String body) {
        return put("/api/admin/obligations/" + code + "/classification").with(user("editor1")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private boolean penalised(String code) {
        return Boolean.TRUE.equals(jdbc.queryForObject("select penalised_theme from obligation where code = ?", Boolean.class, code));
    }

    private Obligation aiObligation(String title) {
        String code = jdbc.queryForObject("select o.code from obligation o join document d on d.id = o.document_id where d.code = 'kyc' "
                + "and o.source = 'ai' and o.retired_at is null and o.title = ?", String.class, title);
        return obligations.findByCode(code).orElseThrow();
    }
}
