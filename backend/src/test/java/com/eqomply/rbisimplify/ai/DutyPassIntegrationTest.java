package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.jobs.AiDutyPassJob;
import com.eqomply.rbisimplify.jobs.JobResult;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import com.eqomply.rbisimplify.jobs.JobRunner;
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
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The AI due and duty type pass on a fresh install with a fake provider (no AI is called): duties dated and sorted,
 * a wording not in RBI's text rejected, editors' rows untouched, change rows written, and the job on the admin list.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class DutyPassIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final LocalDate TODAY = LocalDate.of(2026, 12, 26);

    static final String DATED = "Review risk categories of accounts";
    static final String NOT_IN_TEXT = "Tell customers their new risk category";
    static final String SORTED = "Calculate interest on a 360 day year";
    static final String BAD_SORT = "Monitor accounts for unusual patterns";
    static final String NO_TEXT = "Use alert software for suspicious transactions";
    static final String REVIEWED = "Keep notes of each risk review";
    static final String EDITOR_SORTED = "Explain risk categories in the policy";

    /** Stands in for the provider: answers by duty title and keeps every request it was sent. */
    static class FakeProvider implements Simplifier {
        static final Pattern DUTY = Pattern.compile("\\[Duty (\\S+)]\\nTitle: (.*)");
        final Map<String, DutyPassResult.Item> byTitle = new HashMap<>();
        final List<String> prompts = new CopyOnWriteArrayList<>();

        @Override public boolean available() { return true; }
        @Override public String provider() { return "fake"; }
        @Override public String model() { return "fake-model"; }
        @Override public Answer simplify(String system, String user) { throw new AssertionError("not asked to simplify"); }

        @Override public Reply<DutyPassResult> fillDuties(String system, String user) {
            prompts.add(user);
            List<DutyPassResult.Item> items = new ArrayList<>();
            Matcher m = DUTY.matcher(user);
            while (m.find()) {
                DutyPassResult.Item a = byTitle.get(m.group(2));
                items.add(a == null ? new DutyPassResult.Item(m.group(1), "", "process", List.of())
                        : new DutyPassResult.Item(m.group(1), a.dueWording(), a.dutyType(), a.functions()));
            }
            return Reply.done(new DutyPassResult(items), model(), user.length() / 4, 50L * items.size());
        }
    }

    @TestConfiguration
    static class Setup {
        @Bean @Primary
        Clock fixedClock() {
            return Clock.fixed(TODAY.atTime(12, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant(), ZoneId.of("Asia/Kolkata"));
        }

        @Bean @Primary
        FakeProvider fakeProvider() {
            FakeProvider f = new FakeProvider();
            f.byTitle.put(DATED, new DutyPassResult.Item(null, "At least once in every six months", "process", List.of()));
            f.byTitle.put(NOT_IN_TEXT, new DutyPassResult.Item(null, "within 7 days of the review", "process", List.of()));
            f.byTitle.put(SORTED, new DutyPassResult.Item(null, "", "records", List.of("ops")));
            f.byTitle.put(BAD_SORT, new DutyPassResult.Item(null, "", "urgent", List.of()));
            f.byTitle.put(REVIEWED, new DutyPassResult.Item(null, "at least once in every six months", "records", List.of()));
            f.byTitle.put(EDITOR_SORTED, new DutyPassResult.Item(null, "at least once in every six months", "records", List.of()));
            return f;
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JobRunner jobs;
    @Autowired AiSimplifyService ai;
    @Autowired DocumentRepository documents;
    @Autowired TransactionTemplate tx;
    @Autowired FakeProvider provider;

    @Test
    void theJobIsListedAsARunByHandThatCostsCredits() throws Exception {
        mvc.perform(get("/api/admin/jobs").with(user("editor1"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.jobs[?(@.id == 'ai-duty-pass')].name").value("Fill in due dates and duty types with AI"))
                .andExpect(jsonPath("$.jobs[?(@.id == 'ai-duty-pass')].costsCredits").value(true))
                .andExpect(jsonPath("$.jobs[?(@.id == 'ai-duty-pass')].scheduled").value(false))
                .andExpect(jsonPath("$.jobs[?(@.id == 'ai-duty-pass')].available").value(true))
                .andExpect(jsonPath("$.jobs[?(@.id == 'ai-duty-pass')].nextRunAt").doesNotExist());
    }

    @Test
    void datesAndSortsWhatTheTextSupportsAndNothingElse() {
        readKycWithUnsettledDuties();
        jdbc.update("update obligation set review_state = 'reviewed', reviewed_by = 'editor1', reviewed_at = now() where code = ?", code(REVIEWED));
        jdbc.update("update obligation set classified_by = 'editor' where code = ?", code(EDITOR_SORTED));
        assertEquals("rules/process", sorting(SORTED), "precondition: the rules could only call it a process");
        assertEquals("rules/process", sorting(BAD_SORT), "precondition");
        int editorChangesBefore = editorRowChanges();

        JobResult r = jobs.runAndWait(AiDutyPassJob.ID, Trigger.MANUAL, "editor1");
        assertEquals(JobResult.Outcome.SUCCEEDED, r.outcome(), r::toString);
        assertTrue(((Number) r.details().get("dutiesDated")).intValue() >= 1, r::toString);
        assertTrue(((Number) r.details().get("dutiesSorted")).intValue() >= 1, r::toString);
        assertTrue(((Number) r.details().get("wordingsNotInText")).intValue() >= 1, r::toString);
        assertTrue(((Number) r.details().get("waitingForText")).intValue() >= 1, "documents with no stored text wait");
        assertTrue(r.summary().contains("tokens in"), r.summary());
        String kycPrompt = provider.prompts.stream().filter(p -> p.contains(code(DATED))).findFirst().orElseThrow();
        assertTrue(kycPrompt.contains("[Para 41(1)]"), kycPrompt);

        // Dated by the due rules from RBI's own words; the review state is left alone.
        Map<String, Object> dated = row(DATED);
        assertEquals("recurring", dated.get("due_kind"));
        assertEquals("half_yearly", dated.get("due_frequency"));
        assertEquals("At least once in every six months", dated.get("due_text"));
        assertEquals("unchecked", dated.get("review_state"));
        assertNotNull(dated.get("due_ai_checked_at"));
        assertEquals("At least once in every six months", changedField(DATED, "due"));

        // A wording RBI's text doesn't have is not kept, and the duty isn't asked about again.
        Map<String, Object> rejected = row(NOT_IN_TEXT);
        assertEquals("undated", rejected.get("due_kind"));
        assertNotNull(rejected.get("due_ai_checked_at"));
        assertFalse(changedFields(NOT_IN_TEXT).contains("due"), changedFields(NOT_IN_TEXT)::toString);

        // Sorted with known values only.
        assertEquals("ai/records", sorting(SORTED));
        assertEquals("[\"ops\"]", row(SORTED).get("functions").toString());
        assertEquals("records", changedField(SORTED, "dutyType"));
        assertEquals("rules/process", sorting(BAD_SORT));
        assertNotNull(row(BAD_SORT).get("due_ai_checked_at"));

        // Waiting for RBI's text: not sent, not marked.
        assertNull(row(NO_TEXT).get("due_ai_checked_at"));
        assertTrue(provider.prompts.stream().noneMatch(p -> p.contains(code(NO_TEXT))));

        // Editors' word stands.
        for (String title : List.of(REVIEWED, EDITOR_SORTED)) {
            assertEquals("undated", row(title).get("due_kind"), title);
            assertNull(row(title).get("due_ai_checked_at"), title);
            assertTrue(provider.prompts.stream().noneMatch(p -> p.contains(code(title))), title);
        }
        assertEquals("editor/" + row(EDITOR_SORTED).get("duty_type"), sorting(EDITOR_SORTED));
        assertEquals(editorChangesBefore, editorRowChanges(), "no editor-written obligation changed");
        assertEquals(0, jdbc.queryForObject("select count(*) from obligation_change c join obligation o on o.id = c.obligation_id "
                + "where c.actor = 'ai-duty-pass' and (o.source <> 'ai' or o.review_state = 'reviewed' or o.classified_by = 'editor')",
                Integer.class));

        // The next run carries on with what is left: here nothing, so nothing is sent.
        int sent = provider.prompts.size();
        JobResult again = jobs.runAndWait(AiDutyPassJob.ID, Trigger.MANUAL, "editor1");
        assertEquals(0, ((Number) again.details().get("documentsDone")).intValue(), again::toString);
        assertEquals(sent, provider.prompts.size());
        assertEquals(2, jdbc.queryForObject("select count(*) from audit_log where action = 'RUN_JOB' and entity_id = 'ai-duty-pass' "
                + "and actor = 'editor1'", Integer.class), "each run by hand is audited");
    }

    private void readKycWithUnsettledDuties() {
        List<AiResult.Duty> duties = new ArrayList<>();
        for (String title : List.of(DATED, NOT_IN_TEXT, SORTED, BAD_SORT, REVIEWED, EDITOR_SORTED)) {
            duties.add(new AiResult.Duty(title, "Plain.", List.of("41(1)"), "", "", List.of()));
        }
        duties.add(new AiResult.Duty(NO_TEXT, "Plain.", List.of("53"), "", "", List.of()));
        AiResult reading = new AiResult(AiResult.uncited("A summary."), "", duties, List.of());
        tx.executeWithoutResult(s -> ai.store(documents.findByCode("kyc").orElseThrow(), new Simplifier.Answer(reading, "Done", "m", 1, 1)));
        for (String title : List.of(DATED, NOT_IN_TEXT, SORTED, NO_TEXT)) {
            assertEquals("undated", row(title).get("due_kind"), "precondition: the rules couldn't date " + title);
        }
    }

    private String code(String title) {
        return jdbc.queryForObject("select o.code from obligation o join document d on d.id = o.document_id where d.code = 'kyc' "
                + "and o.source = 'ai' and o.retired_at is null and o.title = ?", String.class, title);
    }

    private Map<String, Object> row(String title) {
        return jdbc.queryForMap("select * from obligation where code = ?", code(title));
    }

    private String sorting(String title) {
        Map<String, Object> r = row(title);
        return r.get("classified_by") + "/" + r.get("duty_type");
    }

    private List<String> changedFields(String title) {
        return jdbc.queryForList("select jsonb_object_keys(c.detail -> 'fields') from obligation_change c join obligation o "
                + "on o.id = c.obligation_id where o.code = ? and c.actor = 'ai-duty-pass'", String.class, code(title));
    }

    private String changedField(String title, String field) {
        return jdbc.queryForObject("select c.detail -> 'fields' -> ? ->> 'new' from obligation_change c join obligation o "
                + "on o.id = c.obligation_id where o.code = ? and c.kind = 'changed' and c.actor = 'ai-duty-pass'",
                String.class, field, code(title));
    }

    private int editorRowChanges() {
        return jdbc.queryForObject("select count(*) from obligation_change c join obligation o on o.id = c.obligation_id "
                + "where o.source = 'editor'", Integer.class);
    }
}
