package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.jobs.AiSimplifyJob;
import com.eqomply.rbisimplify.jobs.JobResult;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import com.eqomply.rbisimplify.jobs.JobRunner;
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
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B7 and B8 on a fresh install with a fake provider: each reading is recorded; a document whose text and prompt are
 * unchanged since its last good reading is not sent again; the monthly budget stops a run; a shadow run leaves the
 * register alone, shows its diff, and is discarded or promoted (keeping codes) with an audit row; a promote after
 * RBI's text changed is refused.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AiRunsIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final String DOC = "md-runs";
    static final String P1 = "An NBFC shall have a Board-approved policy on fraud risk management.";
    static final String P2 = "An NBFC shall report every fraud to the Reserve Bank within 14 days of its detection.";
    static final String P3 = "An NBFC shall keep records of every fraud for at least ten years.";

    static final AiResult.Duty POLICY = new AiResult.Duty("Have a Board-approved fraud policy", "The Board must approve a fraud policy.",
            List.of("1"), "", "policy", List.of("board"), P1);
    static final AiResult.Duty REPORT = new AiResult.Duty("Report frauds to RBI within 14 days", "Report each fraud within 14 days.",
            List.of("2"), "within 14 days of its detection", "return", List.of(), P2);
    static final AiResult.Duty RECORDS = new AiResult.Duty("Keep fraud records for ten years", "Keep records of frauds for ten years.",
            List.of("3"), "", "records", List.of(), P3);
    static final AiResult.Duty NOWHERE = new AiResult.Duty("Train staff on frauds", "Train staff.", List.of("99"), "", "process", List.of());

    /** Stands in for the provider: answers with {@link #next} and counts the calls. */
    static class FakeProvider implements Simplifier {
        volatile AiResult next;
        final AtomicInteger calls = new AtomicInteger();

        @Override public boolean available() { return true; }
        @Override public String provider() { return "fake"; }
        @Override public String model() { return "fake-model"; }
        @Override public Answer simplify(String system, String user) {
            calls.incrementAndGet();
            return new Answer(next, "Done", "fake-model", 1000, 200);
        }
    }

    @TestConfiguration
    static class Setup {
        @Bean @Primary
        FakeProvider fakeProvider() { return new FakeProvider(); }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JobRunner jobs;
    @Autowired FakeProvider provider;
    @Autowired AiProperties props;
    @Autowired ObjectMapper json;

    @BeforeEach
    void loadOnce() {
        if (jdbc.queryForObject("select count(*) from document where code = ?", Integer.class, DOC) > 0) return;
        long doc = jdbc.queryForObject("""
                insert into document (regulator_id, code, doc_type, title, issued_on, text_status)
                select id, ?, 'Master Direction', 'Fraud Risk Management Directions', date '2026-12-01', 'Loaded' from regulator where code = 'RBI'
                returning id""", Long.class, DOC);
        long ch = jdbc.queryForObject("insert into chapter (document_id, code, name, sort_order) values (?, 'c1', 'Chapter I', 1) returning id",
                Long.class, doc);
        int n = 0;
        for (String body : List.of(P1, P2, P3)) {
            n++;
            jdbc.update("insert into paragraph (chapter_id, document_id, no, body, sort_order) values (?, ?, ?, ?, ?)", ch, doc, String.valueOf(n), body, n);
        }
    }

    private JobResult read(Map<String, String> options) {
        return jobs.runAndWait(AiSimplifyJob.ID, Trigger.MANUAL, "editor1", options);
    }

    private Map<String, Object> lastRun() {
        return jdbc.queryForMap("select * from ai_run where document_id = (select id from document where code = ?) order by id desc limit 1", DOC);
    }

    private List<String> liveTitles() {
        return jdbc.queryForList("""
                select title from obligation where document_id = (select id from document where code = ?) and retired_at is null
                 order by sort_order""", String.class, DOC);
    }

    private String codeOf(String title) {
        return jdbc.queryForObject("select code from obligation where title = ? and retired_at is null", String.class, title);
    }

    private JsonNode getJson(String url) throws Exception {
        return json.readTree(mvc.perform(get(url).with(user("editor1"))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    @Order(1)
    void aReadingIsRecordedAndAnUnchangedOneIsNotSentAgain() throws Exception {
        provider.next = new AiResult(AiResult.uncited("A summary."), "", List.of(POLICY, REPORT, NOWHERE), List.of());
        JobResult first = read(Map.of(AiSimplifyJob.DOCUMENTS, DOC));
        assertEquals(JobResult.Outcome.SUCCEEDED, first.outcome(), first::toString);
        assertEquals(1, provider.calls.get());
        Map<String, Object> run = lastRun();
        assertEquals("Done", run.get("outcome"));
        assertEquals(AiSimplifyService.PROMPT_VERSION, run.get("prompt_version"));
        assertEquals("10", run.get("prompt_version"));
        assertEquals("ai-simplify", run.get("job"));
        assertEquals("fake", run.get("provider"));
        assertEquals("fake-model", run.get("model"));
        assertEquals(64, ((String) run.get("input_sha")).length());
        assertEquals(1000L, ((Number) run.get("input_tokens")).longValue());
        assertEquals(3, run.get("duties_returned"));
        assertEquals(2, run.get("duties_kept"));
        assertEquals(false, run.get("shadow"));
        assertEquals(List.of("Have a Board-approved fraud policy", "Report frauds to RBI within 14 days"), liveTitles());

        JsonNode runs = getJson("/api/admin/documents/" + DOC + "/ai-runs");
        assertEquals(1, runs.size());
        assertEquals("Done", runs.get(0).get("outcome").asText());
        assertEquals("10", runs.get(0).get("promptVersion").asText());
        assertEquals(1, runs.get(0).get("dutiesDroppedReasons").get("cites no paragraph in the text").asInt());
        assertEquals(2, runs.get(0).get("dutiesKept").asInt());
        assertTrue(runs.get(0).hasNonNull("startedAt"));

        // Asked to read it again with the same text and prompt: recorded as Unchanged, nothing sent, nothing changed.
        jdbc.update("update document set ai_status = null where code = ?", DOC);
        JobResult again = read(Map.of(AiSimplifyJob.DOCUMENTS, DOC));
        assertEquals(JobResult.Outcome.SUCCEEDED, again.outcome(), again::toString);
        assertEquals(1, provider.calls.get(), "no AI call");
        assertEquals("Unchanged", lastRun().get("outcome"));
        assertEquals(0L, ((Number) lastRun().get("input_tokens")).longValue());
        assertEquals("Done", jdbc.queryForObject("select ai_status from document where code = ?", String.class, DOC));
        assertTrue(again.summary().contains("1 unchanged"), again.summary());
        mvc.perform(get("/api/admin/documents/nope/ai-runs").with(user("editor1"))).andExpect(status().isNotFound());
    }

    @Test
    @Order(2)
    void aShadowRunLeavesTheRegisterAloneAndShowsItsDiff() throws Exception {
        String policyCode = codeOf(POLICY.title());
        List<String> before = liveTitles();
        AiResult.Duty reworded = new AiResult.Duty(REPORT.title(), "Report each fraud to the Reserve Bank within 14 days of detecting it.",
                List.of("2"), "within 14 days of its detection", "return", List.of(), P2);
        provider.next = new AiResult(AiResult.uncited("A shadow summary."), "", List.of(reworded, RECORDS), List.of());
        JobResult r = read(Map.of(AiSimplifyJob.SHADOW, "true", AiSimplifyJob.DOCUMENTS, DOC));
        assertEquals(JobResult.Outcome.SUCCEEDED, r.outcome(), r::toString);
        assertTrue(r.summary().startsWith("Shadow run"), r.summary());
        assertEquals(before, liveTitles(), "the register is unchanged");
        assertEquals("[\"A summary.\"]", jdbc.queryForObject("select summary::text from document where code = ?", String.class, DOC));
        assertEquals(true, lastRun().get("shadow"));
        assertEquals(2, jdbc.queryForObject("select count(*) from obligation_candidate", Integer.class));

        JsonNode diff = getJson("/api/admin/documents/" + DOC + "/candidates");
        assertEquals(((Number) lastRun().get("id")).longValue(), diff.get("aiRunId").asLong());
        assertEquals("10", diff.get("promptVersion").asText());
        assertEquals(1, diff.get("added").size());
        assertEquals(RECORDS.title(), diff.get("added").get(0).get("title").asText());
        assertEquals(1, diff.get("changed").size());
        JsonNode change = diff.get("changed").get(0);
        assertEquals(codeOf(REPORT.title()), change.get("code").asText());
        assertEquals(reworded.plain(), change.get("fields").get("plain").get("new").asText());
        assertEquals(REPORT.plain(), change.get("fields").get("plain").get("old").asText());
        assertEquals(1, diff.get("removed").size());
        assertEquals(policyCode, diff.get("removed").get(0).get("code").asText());

        // Discard: nothing waits any more, the register is the same, and the audit log says who.
        mvc.perform(post("/api/admin/documents/" + DOC + "/candidates/discard").with(user("editor1")).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.discarded").value(2));
        JsonNode empty = getJson("/api/admin/documents/" + DOC + "/candidates");
        assertEquals(0, empty.get("added").size() + empty.get("changed").size() + empty.get("removed").size());
        assertFalse(empty.hasNonNull("aiRunId"));
        assertEquals(before, liveTitles());
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_log where action = 'DISCARD_CANDIDATES' and entity_id = ? and actor = 'editor1'",
                Integer.class, DOC));
        mvc.perform(post("/api/admin/documents/" + DOC + "/candidates/promote").with(user("editor1")).with(csrf()))
                .andExpect(status().isConflict());
    }

    @Test
    @Order(3)
    void promotingAppliesTheShadowReadingAndKeepsCodes() throws Exception {
        String reportCode = codeOf(REPORT.title());
        String policyCode = codeOf(POLICY.title());
        AiResult.Duty reworded = new AiResult.Duty(REPORT.title(), "Report each fraud to the Reserve Bank within 14 days of detecting it.",
                List.of("2"), "within 14 days of its detection", "return", List.of(), P2);
        provider.next = new AiResult(AiResult.uncited("A shadow summary."), "", List.of(reworded, RECORDS), List.of());
        assertEquals(JobResult.Outcome.SUCCEEDED, read(Map.of(AiSimplifyJob.SHADOW, "true", AiSimplifyJob.DOCUMENTS, DOC)).outcome());
        long shadowRun = ((Number) lastRun().get("id")).longValue();

        mvc.perform(post("/api/admin/documents/" + DOC + "/candidates/promote").with(user("editor1")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.added").value(1)).andExpect(jsonPath("$.changed").value(1)).andExpect(jsonPath("$.removed").value(1));
        assertEquals(List.of(REPORT.title(), RECORDS.title()), liveTitles());
        assertEquals(reportCode, codeOf(REPORT.title()), "a matched duty keeps its code");
        assertEquals(reworded.plain(), jdbc.queryForObject("select plain from obligation where code = ?", String.class, reportCode));
        assertNotNull(jdbc.queryForObject("select retired_at from obligation where code = ?", Object.class, policyCode), "unmatched is retired");
        assertEquals("[\"A shadow summary.\"]", jdbc.queryForObject("select summary::text from document where code = ?", String.class, DOC));
        assertNotNull(jdbc.queryForObject("select promoted_at from ai_run where id = ?", Object.class, shadowRun));
        assertEquals(0, jdbc.queryForObject("select count(*) from obligation_candidate", Integer.class));
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_log where action = 'PROMOTE_CANDIDATES' and entity_id = ?", Integer.class, DOC));

        // The promoted reading is now the document's last good reading: the same text and prompt aren't sent again.
        int calls = provider.calls.get();
        jdbc.update("update document set ai_status = null where code = ?", DOC);
        read(Map.of(AiSimplifyJob.DOCUMENTS, DOC));
        assertEquals(calls, provider.calls.get());
        assertEquals("Unchanged", lastRun().get("outcome"));
    }

    @Test
    @Order(4)
    void promoteIsRefusedOnceRbisTextChanged() throws Exception {
        provider.next = new AiResult(AiResult.uncited("Another."), "", List.of(REPORT, RECORDS, POLICY), List.of());
        read(Map.of(AiSimplifyJob.SHADOW, "true", AiSimplifyJob.DOCUMENTS, DOC));
        jdbc.update("update paragraph set body = body || ' Amended.' where no = '3' and document_id = (select id from document where code = ?)", DOC);
        List<String> before = liveTitles();
        mvc.perform(post("/api/admin/documents/" + DOC + "/candidates/promote").with(user("editor1")).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("RBI's text of " + DOC + " has changed since the shadow run read it. Run it again."));
        assertEquals(before, liveTitles());
        mvc.perform(post("/api/admin/documents/" + DOC + "/candidates/discard").with(user("editor1")).with(csrf())).andExpect(status().isOk());
    }

    @Test
    @Order(5)
    void theMonthlyBudgetStopsARunBeforeTheNextDocument() {
        int calls = provider.calls.get();
        props.setMonthlyTokenBudget(1000);
        try {
            jdbc.update("update document set ai_status = null where code = ?", DOC);
            JobResult r = read(Map.of(AiSimplifyJob.DOCUMENTS, DOC));
            assertEquals(JobResult.Outcome.FAILED, r.outcome(), r::toString);
            assertEquals(AiRunLog.BUDGET_REACHED, r.error());
            assertEquals(calls, provider.calls.get(), "nothing sent");
            assertEquals("Stopped early", lastRun().get("outcome"));
            assertEquals(AiRunLog.BUDGET_REACHED, lastRun().get("stopped_early"));
        } finally {
            props.setMonthlyTokenBudget(0);
        }
    }

    @Test
    @Order(6)
    void runOptionsAreChecked() throws Exception {
        mvc.perform(post("/api/admin/jobs/ai-simplify/run?bogus=1").with(user("editor1")).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/jobs/ai-simplify/run?shadow=maybe").with(user("editor1")).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/jobs/rss-ingest/run?shadow=true").with(user("editor1")).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/documents/nope/shadow-run").with(user("editor1")).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/documents/" + DOC + "/candidates")).andExpect(status().isUnauthorized());
    }
}
