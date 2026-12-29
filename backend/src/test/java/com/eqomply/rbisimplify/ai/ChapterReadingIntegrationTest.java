package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.jobs.AiSimplifyJob;
import com.eqomply.rbisimplify.jobs.JobResult;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import com.eqomply.rbisimplify.jobs.JobRunner;
import com.eqomply.rbisimplify.obligation.TrustGate;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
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

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * C1 on a fresh install with a fake provider: a document with chapters is read one chapter per call with the same
 * Preliminary text first each time; the limit of 25 duties is per chapter; the duties of all chapters are stored in one
 * go; the run record has the document's row and one row per call; a chapter at its limit makes the trust gate count the
 * document; a failed chapter stores nothing; the duty-sentence scan follows the reading.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ChapterReadingIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final String DOC = "md-chapters";
    static final int REPORTING = 30;

    /** One reply per part, by the part's label; records every call. */
    static class FakeProvider implements Simplifier {
        final List<String[]> calls = new CopyOnWriteArrayList<>();
        volatile boolean failRecords;

        @Override public boolean available() { return true; }
        @Override public String provider() { return "fake"; }
        @Override public String model() { return "fake-model"; }
        @Override public Answer simplify(String system, String user) {
            calls.add(new String[]{system, user});
            if (user.contains("label=\"Preliminary\"")) {
                return new Answer(new AiResult(AiResult.uncited("These Directions are about frauds.", "They cover banks."), "", List.of(),
                        List.of()), "Done", "fake-model", 900, 100);
            }
            if (user.contains("label=\"Chapter II: Reporting\"")) {
                List<AiResult.Duty> duties = new ArrayList<>();
                for (int i = 0; i < REPORTING; i++) {
                    int para = 3 + i;
                    duties.add(new AiResult.Duty("Report fraud kind " + para, "Report fraud kind " + para + " to RBI.", List.of(String.valueOf(para)),
                            "", "return", List.of(), reporting(para)));
                }
                return new Answer(new AiResult(AiResult.uncited("Banks report frauds.", "Extra."), "", duties,
                        List.of(new AiResult.Consequence("Penalty under section 47A.", List.of("3")))), "Done", "fake-model", 1200, 400);
            }
            if (failRecords) return new Answer(null, "Failed: timeout", "fake-model", 0, 0);
            return new Answer(new AiResult(AiResult.uncited("Banks keep records."), "", List.of(
                    new AiResult.Duty("Keep fraud records for ten years", "Keep records.", List.of("33"), "", "records", List.of(), RECORDS)),
                    List.of()), "Done", "fake-model", 800, 120);
        }
    }

    static String reporting(int para) { return "Banks shall report fraud kind " + para + " to the Reserve Bank within 14 days."; }

    static final String RECORDS = "Banks shall keep records of every fraud for ten years.";
    static final String MISSED = "Banks shall appoint a fraud monitoring officer.";

    @TestConfiguration
    static class Setup {
        @Bean @Primary
        FakeProvider fakeProvider() { return new FakeProvider(); }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JobRunner jobs;
    @Autowired FakeProvider provider;
    @Autowired TrustGate gate;
    @Autowired ObjectMapper json;

    @BeforeEach
    void loadOnce() {
        if (jdbc.queryForObject("select count(*) from document where code = ?", Integer.class, DOC) > 0) return;
        long doc = jdbc.queryForObject("""
                insert into document (regulator_id, code, doc_type, title, issued_on, text_status, published)
                select id, ?, 'Master Direction', 'Fraud Directions in chapters', date '2026-12-01', 'Loaded', true from regulator where code = 'RBI'
                returning id""", Long.class, DOC);
        long c1 = chapter(doc, "c1", "Chapter I: Preliminary", 1);
        para(c1, doc, "1", "These Directions shall come into force on April 1, 2027.", 1);
        para(c1, doc, "2", "In these Directions, 'fraud' means a deliberate act of omission or commission.", 2);
        long c2 = chapter(doc, "c2", "Chapter II: Reporting", 2);
        for (int i = 0; i < REPORTING; i++) para(c2, doc, String.valueOf(3 + i), reporting(3 + i), i + 1);
        long c3 = chapter(doc, "c3", "Chapter III: Records", 3);
        para(c3, doc, "33", RECORDS, 1);
        para(c3, doc, "34", MISSED, 2);
    }

    long chapter(long doc, String code, String name, int order) {
        return jdbc.queryForObject("insert into chapter (document_id, code, name, sort_order) values (?, ?, ?, ?) returning id",
                Long.class, doc, code, name, order);
    }

    void para(long chapter, long doc, String no, String body, int order) {
        jdbc.update("insert into paragraph (chapter_id, document_id, no, body, sort_order) values (?, ?, ?, ?, ?)", chapter, doc, no, body, order);
    }

    JobResult read() {
        return jobs.runAndWait(AiSimplifyJob.ID, Trigger.MANUAL, "editor1", Map.of(AiSimplifyJob.DOCUMENTS, DOC));
    }

    List<Map<String, Object>> runs() {
        return jdbc.queryForList("select * from ai_run where document_id = (select id from document where code = ?) order by id", DOC);
    }

    int live() {
        return jdbc.queryForObject("""
                select count(*) from obligation where document_id = (select id from document where code = ?) and retired_at is null""",
                Integer.class, DOC);
    }

    @Test
    @Order(1)
    void eachChapterIsOneCallWithTheSamePreliminaryTextFirstAndTheLimitIsPerChapter() throws Exception {
        JobResult r = read();
        assertEquals(JobResult.Outcome.SUCCEEDED, r.outcome(), r::toString);
        assertEquals(3, provider.calls.size(), "one call per part: Preliminary, Chapter II, Chapter III");
        String prefix = null;
        for (String[] call : provider.calls) {
            assertTrue(call[0].contains("one part at a time"), "the system prompt explains the parts");
            String before = call[1].substring(0, call[1].indexOf("\n<part "));
            if (prefix == null) prefix = before;
            assertEquals(prefix, before, "every call starts with the same text");
        }
        assertTrue(prefix.contains("<preliminary_text>") && prefix.contains("[Para 2]") && !prefix.contains("[Para 3]"));

        assertEquals(26, live(), "25 from Chapter II (its limit) and 1 from Chapter III: more than 25 in all");
        assertEquals(26, (int) jdbc.queryForObject("""
                select count(distinct code) from obligation where document_id = (select id from document where code = ?)""", Integer.class, DOC));
        assertEquals(26, (int) jdbc.queryForObject("""
                select count(*) from obligation_change where document_id = (select id from document where code = ?) and kind = 'added'""",
                Integer.class, DOC), "stored in one go");
        assertEquals("[\"These Directions are about frauds.\", \"They cover banks.\", \"Banks report frauds.\", \"Banks keep records.\"]",
                jdbc.queryForObject("select summary::text from document where code = ?", String.class, DOC));
        assertEquals(java.sql.Date.valueOf("2027-04-01"), jdbc.queryForObject("""
                select in_force_from from obligation where title = 'Keep fraud records for ten years'""", java.sql.Date.class),
                "the commencement sentence of the Preliminary chapter dates the duty");

        List<Map<String, Object>> rows = runs();
        assertEquals(4, rows.size());
        Map<String, Object> docRow = rows.stream().filter(x -> "ai-simplify".equals(x.get("job"))).findFirst().orElseThrow();
        assertEquals("10", docRow.get("prompt_version"));
        assertEquals("Done", docRow.get("outcome"));
        assertEquals(31, docRow.get("duties_returned"));
        assertEquals(26, docRow.get("duties_kept"));
        assertEquals(true, docRow.get("cap_hit"));
        assertEquals(2900L, ((Number) docRow.get("input_tokens")).longValue(), "the document row carries the calls' totals");
        assertTrue(docRow.get("duties_dropped_reasons").toString().contains("over the limit of 25"));
        List<Map<String, Object>> chapters = rows.stream().filter(x -> AiRunLog.CHAPTER_JOB.equals(x.get("job"))).toList();
        assertEquals(List.of("Preliminary", "Chapter II: Reporting", "Chapter III: Records"), chapters.stream().map(x -> x.get("chunk")).toList());
        for (Map<String, Object> c : chapters) assertEquals(docRow.get("id"), c.get("parent_run_id"));
        assertEquals(List.of(false, true, false), chapters.stream().map(x -> x.get("cap_hit")).toList());
        assertEquals(25, chapters.get(1).get("duties_kept"));

        TrustGate.Metrics m = gate.metrics();
        assertTrue(m.documentsCapHitCodes().contains(DOC), "a chapter at its limit makes the document count");
        assertFalse(gate.state().met());
        assertTrue(gate.state().reasons().stream().anyMatch(x -> x.contains("limit of 25 duties in a chapter")), gate.state().reasons()::toString);

        // The duty-sentence scan followed the reading: the 5 reporting sentences past Chapter II's limit and paragraph 34 are open.
        assertEquals(6, (int) jdbc.queryForObject("""
                select count(*) from duty_sentence where disposition = 'open' and document_id = (select id from document where code = ?)""",
                Integer.class, DOC));
        assertTrue(m.documentsIncompleteCodes().contains(DOC));

        JsonNode list = json.readTree(mvc.perform(get("/api/admin/documents/" + DOC + "/ai-runs").with(user("editor1")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(4, list.size());
        assertTrue(list.toString().contains("\"chunk\":\"Chapter II: Reporting\""));
    }

    @Test
    @Order(2)
    void anUnchangedDocumentIsNotSentAgainAndAFailedChapterStoresNothing() {
        jdbc.update("update document set ai_status = null where code = ?", DOC);
        int before = provider.calls.size();
        assertEquals(JobResult.Outcome.SUCCEEDED, read().outcome());
        assertEquals(before, provider.calls.size(), "same text, same prompt: no call");

        jdbc.update("update paragraph set body = ? where no = '34' and document_id = (select id from document where code = ?)",
                MISSED + " The officer shall report to the Board.", DOC);
        jdbc.update("update document set ai_status = null where code = ?", DOC);
        provider.failRecords = true;
        read();
        assertEquals(before + 3, provider.calls.size());
        Map<String, Object> last = runs().stream().filter(x -> "ai-simplify".equals(x.get("job"))).reduce((a, b) -> b).orElseThrow();
        assertEquals("Failed", last.get("outcome"));
        assertTrue(last.get("error").toString().contains("part 3 of 3"), last.get("error").toString());
        assertEquals(26, live(), "nothing stored, nothing retired");
        assertEquals("Failed", jdbc.queryForObject("select ai_status from document where code = ?", String.class, DOC));
        assertEquals(3, (int) jdbc.queryForObject("select count(*) from ai_run where parent_run_id = ?", Integer.class, last.get("id")));
        provider.failRecords = false;
    }
}
