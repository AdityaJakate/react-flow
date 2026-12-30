package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.ai.AiObligationSync;
import com.eqomply.rbisimplify.ai.AiResult;
import com.eqomply.rbisimplify.ai.DutyCheckResult;
import com.eqomply.rbisimplify.ai.Simplifier;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.jobs.AiCheckJob;
import com.eqomply.rbisimplify.jobs.AiSimplifyJob;
import com.eqomply.rbisimplify.jobs.DeleteReportContactsJob;
import com.eqomply.rbisimplify.jobs.JobResult;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import com.eqomply.rbisimplify.jobs.JobRunner;
import com.eqomply.rbisimplify.obligation.ParagraphIndex;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Phase 2, C5 to C12 on a fresh install with a fake AI provider and audit dice that sample every line: verdicts and
 * their record, locks and the memory of rejected duties, second checks by another editor, the blind audit, batch
 * accept, the risk-ordered queue, the AI checker, readers' reports with tracking and masked contacts, and the terms version.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class VerdictsIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final String DOC = "md-verdicts";
    static final String P1 = "An NBFC shall have a Board-approved policy on fraud risk management.";
    static final String P2 = "An NBFC shall report every fraud to the Reserve Bank within 14 days of its detection.";
    static final String P3 = "An NBFC shall keep records of every fraud for at least ten years.";
    static final String P4 = "An NBFC shall keep a register of complaints. An NBFC shall name a grievance officer on its website.";
    static final String P5 = "An NBFC shall train its staff on fraud risks.";
    static final String P6 = "An NBFC shall review its fraud policy.";

    static final AiResult.Duty POLICY = new AiResult.Duty("Have a Board-approved fraud policy", "The Board must approve a fraud policy.",
            List.of("1"), "", "policy", List.of("board"), P1);
    static final AiResult.Duty REPORT = new AiResult.Duty("Report frauds to RBI within 14 days", "Report each fraud within 14 days.",
            List.of("2"), "within 14 days of its detection", "return", List.of(), P2);
    static final AiResult.Duty RECORDS = new AiResult.Duty("Keep fraud records for at least ten years", "Keep records of frauds for at least ten years.",
            List.of("3"), "", "records", List.of(), P3);
    static final AiResult.Duty COMPLAINTS = new AiResult.Duty("Keep a register of complaints and name a grievance officer",
            "Keep a register of complaints and name a grievance officer on the website.", List.of("4"), "", "process", List.of(), null);
    static final AiResult.Duty TRAIN = new AiResult.Duty("Train staff on fraud risks", "Train the staff on fraud risks.",
            List.of("5"), "", "process", List.of(), P5);
    static final AiResult.Duty REVIEW = new AiResult.Duty("Review the fraud policy", "Review the fraud policy.",
            List.of("6"), "", "process", List.of(), P6);

    /** Answers the reading with {@link #reading}, and the checker "partly" for the records duty, "supports" for the rest. */
    static class FakeProvider implements Simplifier {
        volatile AiResult reading;
        @Override public boolean available() { return true; }
        @Override public String provider() { return "fake"; }
        @Override public String model() { return "fake-model"; }
        @Override public Answer simplify(String system, String user) { return new Answer(reading, "Done", "fake-model", 1000, 200); }
        @Override public Reply<DutyCheckResult> checkDuty(String system, String user) {
            boolean doubt = user.contains("records of frauds");
            return Reply.done(new DutyCheckResult(doubt ? "partly" : "supports", doubt ? "The sentence says at least ten years." : "It matches."),
                    "fake-model", 300, 20);
        }
    }

    @TestConfiguration
    static class Setup {
        @Bean @Primary
        FakeProvider fakeProvider() { return new FakeProvider(); }

        /** Every line checked by one editor goes to the audit. */
        @Bean @Primary
        AuditDice alwaysAudit() { return (key, percent) -> percent > 0; }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JobRunner jobs;
    @Autowired FakeProvider provider;
    @Autowired ObjectMapper json;
    @Autowired AiObligationSync sync;
    @Autowired DocumentRepository documents;
    @Autowired TransactionTemplate tx;

    @BeforeEach
    void loadOnce() {
        if (jdbc.queryForObject("select count(*) from document where code = ?", Integer.class, DOC) > 0) return;
        long doc = jdbc.queryForObject("""
                insert into document (regulator_id, code, doc_type, title, issued_on, text_status, published)
                select id, ?, 'Master Direction', 'Fraud Directions for review', date '2026-12-20', 'Loaded', true from regulator where code = 'RBI'
                returning id""", Long.class, DOC);
        long ch = jdbc.queryForObject("insert into chapter (document_id, code, name, sort_order) values (?, 'c1', 'Chapter I', 1) returning id",
                Long.class, doc);
        int n = 0;
        for (String body : List.of(P1, P2, P3, P4, P5, P6)) {
            n++;
            jdbc.update("insert into paragraph (chapter_id, document_id, no, body, sort_order) values (?, ?, ?, ?, ?)", ch, doc, String.valueOf(n), body, n);
        }
        provider.reading = new AiResult(AiResult.uncited("A summary."), "", List.of(POLICY, REPORT, RECORDS, COMPLAINTS, TRAIN, REVIEW), List.of());
        JobResult r = jobs.runAndWait(AiSimplifyJob.ID, Trigger.MANUAL, "editor1", Map.of(AiSimplifyJob.DOCUMENTS, DOC));
        assertEquals(JobResult.Outcome.SUCCEEDED, r.outcome(), r::toString);
    }

    String code(String title) {
        return jdbc.queryForObject("select code from obligation where title = ? and document_id = (select id from document where code = ?)",
                String.class, title, DOC);
    }

    JsonNode read(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    ResultActions verdict(String code, String editor, Object body) throws Exception {
        return mvc.perform(post("/api/admin/obligations/" + code + "/verdict").with(user(editor)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    JsonNode get(String url, String editor) throws Exception {
        return read(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url).with(user(editor)))
                .andExpect(status().isOk()));
    }

    // ---------- C5, C7: accept, audit ----------

    @Test
    @Order(1)
    void anAcceptIsRecordedAndSampledForABlindAuditThatAnotherEditorFails() throws Exception {
        String policy = code(POLICY.title());
        JsonNode item = get("/api/admin/review/items/" + policy, "editor1");
        assertEquals(64, item.get("textSha").asText().length());
        assertFalse(item.get("highRisk").asBoolean());

        JsonNode done = read(verdict(policy, "editor1", Map.of("verdict", "accept", "aiLineSha", item.get("aiLineSha").asText())).andExpect(status().isOk()));
        assertEquals("accept", done.get("verdict").asText());
        assertFalse(done.hasNonNull("secondCheck"));
        assertEquals("reviewed", done.at("/item/reviewState").asText());

        JsonNode mine = get("/api/admin/audit-queue", "editor1");
        assertEquals(1, mine.get("hiddenYours").asLong(), "an editor never audits their own line");
        assertEquals(0, mine.get("total").asLong());
        JsonNode other = get("/api/admin/audit-queue", "editor2");
        assertEquals(1, other.get("total").asLong());
        JsonNode a = other.at("/items/0");
        assertEquals("accepted", a.get("sampleKind").asText());
        assertEquals(policy, a.at("/duty/code").asText());
        assertFalse(a.get("duty").hasNonNull("reviewedBy"), "blind: who checked it is not shown");
        assertFalse(a.at("/duty/sourceTag").hasNonNull("reviewedBy"));

        long id = a.get("id").asLong();
        mvc.perform(post("/api/admin/audit/" + id).with(user("editor1")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"verdict\":\"pass\"}")).andExpect(status().isConflict());
        mvc.perform(post("/api/admin/audit/" + id).with(user("editor2")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"verdict\":\"fail\"}")).andExpect(status().isBadRequest());
        JsonNode failed = read(mvc.perform(post("/api/admin/audit/" + id).with(user("editor2")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"verdict\":\"fail\",\"reasonCode\":\"condition_left_out\",\"note\":\"The Board approves it yearly.\"}")).andExpect(status().isOk()));
        assertEquals(List.of(policy), List.of(failed.at("/reopened/0").asText()));
        JsonNode back = get("/api/admin/review/items/" + policy, "editor1");
        assertEquals("unchecked", back.get("reviewState").asText());
        assertEquals("audit_failed", back.get("reopenedReason").asText());
        assertTrue(back.get("riskReasons").toString().contains("audit_failed"));

        JsonNode history = get("/api/admin/obligations/" + policy + "/history", "editor1");
        assertEquals(List.of("take_back", "accept"), List.of(history.at("/items/0/verdict").asText(), history.at("/items/1/verdict").asText()));
        assertEquals("editor2", history.at("/items/0/actor").asText());
        assertEquals("A condition was left out", history.at("/items/0/reasonLabel").asText());
        mvc.perform(post("/api/admin/audit/" + id).with(user("editor2")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"verdict\":\"pass\"}")).andExpect(status().isConflict());
        assertThrows(Exception.class, () -> jdbc.update("update obligation_review set note = 'x'"), "the record is append-only");
    }

    // ---------- C5, C7: edit, second check, locks ----------

    @Test
    @Order(2)
    void anEditChangingANumberWaitsForAnotherEditorAndIsLocked() throws Exception {
        String records = code(RECORDS.title());
        JsonNode item = get("/api/admin/review/items/" + records, "editor1");
        verdict(records, "editor1", Map.of("verdict", "edit", "changes", Map.of("title", "Keep fraud records for 8 years"))).andExpect(status().isBadRequest());
        verdict(records, "editor1", Map.of("verdict", "accept", "aiLineSha", "0".repeat(64))).andExpect(status().isConflict());

        JsonNode done = read(verdict(records, "editor1", Map.of("verdict", "edit", "reasonCode", "wrong_date_or_number",
                "aiLineSha", item.get("aiLineSha").asText(),
                "changes", Map.of("title", "Keep fraud records for at least eight years", "plain", "Keep records of frauds for at least eight years.")))
                .andExpect(status().isOk()));
        assertEquals("pending", done.get("secondCheck").asText());
        assertTrue(done.get("message").asText().contains("number or date"), done.get("message").asText());
        assertEquals("SECOND_CHECK_PENDING", done.at("/item/sourceTag/kind").asText());
        assertEquals("edit", done.at("/item/secondCheck/reason").asText());
        assertEquals(List.of("title", "plain"), List.of(done.at("/item/lockedFields/0").asText(), done.at("/item/lockedFields/1").asText()));

        verdict(records, "editor1", Map.of("verdict", "second_check_pass")).andExpect(status().isConflict());
        verdict(records, "editor2", Map.of("verdict", "accept")).andExpect(status().isConflict());
        JsonNode queue = get("/api/admin/second-checks", "editor1");
        assertEquals(1, queue.get("yours").asLong());
        assertTrue(queue.get("note").isTextual(), "one editor account: the screen says lines stay pending");
        JsonNode theirs = get("/api/admin/second-checks", "editor2");
        assertTrue(theirs.get("items").toString().contains(records));

        verdict(records, "editor2", Map.of("verdict", "second_check_pass")).andExpect(status().isOk());
        JsonNode after = get("/api/admin/review/items/" + records, "editor1");
        assertEquals("REVIEWED", after.at("/sourceTag/kind").asText());
        assertEquals("Keep fraud records for at least eight years", after.get("title").asText());
        JsonNode history = get("/api/admin/obligations/" + records + "/history", "editor1");
        assertEquals("second_check_pass", history.at("/items/0/verdict").asText());
        assertEquals("Keep fraud records for at least ten years", history.at("/items/1/changes/title/before").asText());
        assertEquals("Keep fraud records for at least eight years", history.at("/items/1/changes/title/after").asText());

        // A new AI reading keeps the editor's words and stays matched to the duty.
        tx.executeWithoutResult(s -> {
            var d = documents.findByCode(DOC).orElseThrow();
            sync.sync(d, List.of(new AiObligationSync.Duty(RECORDS.title(), RECORDS.plain(), "3", P3, "", "records", List.of())), ParagraphIndex.of(d));
        });
        assertEquals("Keep fraud records for at least eight years",
                jdbc.queryForObject("select title from obligation where code = ?", String.class, records));
        assertNull(jdbc.queryForObject("select retired_at from obligation where code = ?", java.sql.Timestamp.class, records));
        // the others were not in that reading and had no locks, so it retired them; bring the document back
        provider.reading = new AiResult(AiResult.uncited("A summary."), "", List.of(POLICY, REPORT, RECORDS, COMPLAINTS, TRAIN, REVIEW), List.of());
        tx.executeWithoutResult(s -> {
            var d = documents.findByCode(DOC).orElseThrow();
            jdbc.update("update obligation set retired_at = null where document_id = ? and retired_reason is null", d.id);
        });
    }

    // ---------- C5, C7: high-risk accept and reject, rejection memory, take back ----------

    @Test
    @Order(3)
    void aHighRiskRejectWaitsForASecondCheckAndTheAiDoesNotAddItBack() throws Exception {
        String report = code(REPORT.title());
        JsonNode item = get("/api/admin/review/items/" + report, "editor1");
        assertTrue(item.get("highRisk").asBoolean());
        verdict(report, "editor1", Map.of("verdict", "reject")).andExpect(status().isBadRequest());
        JsonNode pending = read(verdict(report, "editor1", Map.of("verdict", "reject", "reasonCode", "not_entity_duty")).andExpect(status().isOk()));
        assertEquals("pending", pending.get("secondCheck").asText());
        assertTrue(pending.at("/item/retiredAt").isMissingNode() || pending.at("/item/retiredAt").isNull(), "still in the register");
        JsonNode passed = read(verdict(report, "editor2", Map.of("verdict", "second_check_pass")).andExpect(status().isOk()));
        assertEquals(List.of(report), List.of(passed.at("/retired/0").asText()));
        assertEquals("rejected", passed.at("/item/retiredReason").asText());

        AiObligationSync.Result again = tx.execute(s -> {
            var d = documents.findByCode(DOC).orElseThrow();
            return sync.sync(d, List.of(new AiObligationSync.Duty("Report frauds to the RBI within 14 days", "x", "2", P2,
                    "within 14 days of its detection", "return", List.of())), ParagraphIndex.of(d));
        });
        assertEquals(1, again.notAddedBack());
        jdbc.update("update obligation set retired_at = null where document_id = (select id from document where code = ?) and retired_reason is null", DOC);

        verdict(report, "editor1", Map.of("verdict", "accept")).andExpect(status().isConflict());
        JsonNode back = read(verdict(report, "editor1", Map.of("verdict", "take_back")).andExpect(status().isOk()));
        assertFalse(back.get("item").hasNonNull("retiredAt"), "taken back: in the register again");
        assertEquals(1, jdbc.queryForObject("select count(*) from obligation_rejection where obligation_code = ? and withdrawn_at is not null",
                Integer.class, report));

        JsonNode accepted = read(verdict(report, "editor1", Map.of("verdict", "accept")).andExpect(status().isOk()));
        assertEquals("high_risk_accept", accepted.at("/item/secondCheck/reason").asText(), "a return in full mode needs a second editor");
        JsonNode view = read(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/documents/" + DOC)));
        boolean shown = false;
        for (JsonNode o : view.get("obligations")) {
            if (!o.get("code").asText().equals(report)) continue;
            assertEquals("SECOND_CHECK_PENDING", o.at("/sourceTag/kind").asText());
            assertEquals("high_risk_accept", o.at("/sourceTag/secondCheckReason").asText());
            shown = true;
        }
        assertTrue(shown, "readers see it with its label");
    }

    // ---------- C5: split, merge, add ----------

    @Test
    @Order(4)
    void splitMergeAndAddMakeEditorDutiesAndKeepTheRecord() throws Exception {
        String complaints = code(COMPLAINTS.title());
        JsonNode split = read(verdict(complaints, "editor1", Map.of("verdict", "split", "reasonCode", "two_duties_in_one", "splitInto", List.of(
                Map.of("title", "Keep a register of complaints", "quote", "An NBFC shall keep a register of complaints."),
                Map.of("title", "Name a grievance officer on the website", "para", "4")))).andExpect(status().isOk()));
        List<String> created = List.of(split.at("/created/0").asText(), split.at("/created/1").asText());
        assertEquals(List.of("ed-" + DOC + "-1", "ed-" + DOC + "-2"), created);
        assertEquals("split", split.at("/item/retiredReason").asText());
        assertEquals(created, List.of(split.at("/item/replacedBy/0").asText(), split.at("/item/replacedBy/1").asText()));
        JsonNode first = get("/api/admin/review/items/" + created.get(0), "editor1");
        assertEquals("editor", first.get("source").asText());
        assertEquals("reviewed", first.get("reviewState").asText());
        verdict(complaints, "editor1", Map.of("verdict", "take_back")).andExpect(status().isConflict());

        String train = code(TRAIN.title()), review = code(REVIEW.title());
        JsonNode merged = read(verdict(train, "editor1", Map.of("verdict", "merge", "reasonCode", "two_duties_in_one", "mergeWith", List.of(review),
                "changes", Map.of("title", "Train staff on fraud risks and review the fraud policy"))).andExpect(status().isOk()));
        assertEquals(List.of(review), List.of(merged.at("/retired/0").asText()));
        assertEquals("merged", jdbc.queryForObject("select retired_reason from obligation where code = ?", String.class, review));
        String elsewhere = jdbc.queryForObject("select code from obligation where document_id <> (select id from document where code = ?) limit 1",
                String.class, DOC);
        verdict(train, "editor1", Map.of("verdict", "merge", "reasonCode", "two_duties_in_one", "mergeWith", List.of(elsewhere)))
                .andExpect(status().isBadRequest());
        verdict(train, "editor1", Map.of("verdict", "merge", "reasonCode", "other", "mergeWith", List.of(review))).andExpect(status().isBadRequest());

        mvc.perform(post("/api/admin/documents/" + DOC + "/duties").with(user("editor1")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Report frauds\",\"para\":\"99\"}")).andExpect(status().isBadRequest());
        JsonNode added = read(mvc.perform(post("/api/admin/documents/" + DOC + "/duties").with(user("editor1")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Review the fraud policy every year\",\"para\":\"6\","
                        + "\"quote\":\"An NBFC shall review its fraud policy.\",\"dutyType\":\"policy\"}")).andExpect(status().isCreated()));
        assertEquals("add", added.get("verdict").asText());
        assertEquals("ed-" + DOC + "-3", added.get("code").asText());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/review/reasons").with(user("editor1")))
                .andExpect(jsonPath("$.length()").value(8));
    }

    // ---------- C6: queue ----------

    @Test
    @Order(5)
    void theQueueComesInRiskOrderAndOneDocumentAtATimeWithProgress() throws Exception {
        JsonNode page = get("/api/admin/review/queue?document=" + DOC + "&size=50", "editor1");
        List<String> groups = new ArrayList<>();
        page.get("items").forEach(i -> groups.add(i.get("riskGroup").asText()));
        List<String> sorted = new ArrayList<>(groups);
        sorted.sort(Comparator.comparingInt(g -> List.of("reports", "high_risk", "failed_checks", "rest").indexOf(g)));
        assertEquals(sorted, groups, "groups in order");
        assertTrue(page.get("progress") == null || page.get("progress").isNull(), "progress only in document mode");

        JsonNode doc = get("/api/admin/review/queue?document=" + DOC + "&mode=document&size=50", "editor1");
        JsonNode progress = doc.get("progress");
        assertEquals(DOC, progress.get("document").asText());
        assertEquals(progress.get("total").asInt(), progress.get("left").asInt() + progress.get("done").asInt());
        assertEquals(progress.get("total").asInt(), doc.get("total").asInt(), "every live duty, checked or not, is listed in document mode");
        assertEquals(doc.get("total").asInt(), get("/api/admin/review/queue?document=" + DOC + "&mode=document&state=reviewed&size=50", "editor1")
                .get("total").asInt(), "document mode ignores the state");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/review/queue").param("mode", "document")
                .with(user("editor1"))).andExpect(status().isBadRequest());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/review/queue").param("order", "random")
                .with(user("editor1"))).andExpect(status().isBadRequest());
        JsonNode register = get("/api/admin/review/queue?order=register&size=5", "editor1");
        assertEquals(5, register.get("items").size());
    }

    // ---------- C8: batch accept ----------

    @Test
    @Order(6)
    void batchAcceptTakesCleanLinesAndAnAuditFailReopensTheWholeBatch() throws Exception {
        // Two clean, low-risk lines: placed exact quotes on paragraphs 1 and 3 pass every check.
        jdbc.update("update obligation set review_state = 'unchecked', reviewed_by = null, reviewed_at = null, second_check = null, "
                + "reopened_reason = null where code in (?, ?)", code(POLICY.title()), code("Keep fraud records for at least eight years"));
        JsonNode eligibility = get("/api/admin/documents/" + DOC + "/batch-accept", "editor1");
        assertTrue(eligibility.get("enabled").asBoolean());
        assertTrue(eligibility.get("note").asText().contains("One in five"));
        List<String> eligible = new ArrayList<>();
        eligibility.get("eligible").forEach(e -> eligible.add(e.asText()));
        assertFalse(eligible.contains(code(REPORT.title())), "high risk");

        String report = code(REPORT.title());
        mvc.perform(post("/api/admin/documents/" + DOC + "/batch-accept").with(user("editor1")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("codes", List.of(report))))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString(report)));
        assertFalse(eligible.isEmpty(), eligibility.toString());
        JsonNode done = read(mvc.perform(post("/api/admin/documents/" + DOC + "/batch-accept").with(user("editor1")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("codes", eligible)))).andExpect(status().isOk()));
        assertEquals(eligible.size(), done.get("accepted").size());
        assertEquals((int) Math.ceil(eligible.size() / 5.0), done.get("sampledForAudit").asInt());
        String batchId = done.get("batchId").asText();

        long auditId = jdbc.queryForObject("select id from obligation_audit where batch_id = ? limit 1", Long.class, batchId);
        JsonNode failed = read(mvc.perform(post("/api/admin/audit/" + auditId).with(user("editor2")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"verdict\":\"fail\",\"reasonCode\":\"wording_unclear\"}")).andExpect(status().isOk()));
        assertTrue(failed.get("batchReopened").asBoolean());
        assertEquals(eligible.size(), failed.get("reopened").size());
        for (String c : eligible)
            assertEquals("unchecked", jdbc.queryForObject("select review_state from obligation where code = ?", String.class, c));

        // 1 of 1 batch lines audited this month had an error: batch accept is off.
        mvc.perform(post("/api/admin/documents/" + DOC + "/batch-accept").with(user("editor1")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("codes", eligible)))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.startsWith("Batch accept is off")));

        JsonNode stats = get("/api/admin/review-stats", "editor1");
        assertFalse(stats.at("/batch/enabled").asBoolean());
        assertEquals(8, stats.get("types").size());
        assertEquals("full", stats.at("/types/0/mode").asText());
        assertEquals(10, stats.at("/rules/auditPercent").asInt());
    }

    // ---------- C9: AI checker ----------

    @Test
    @Order(7)
    void theAiCheckerKeepsItsAnswerAndOnlyLowersALabel() throws Exception {
        JobResult r = jobs.runAndWait(AiCheckJob.ID, Trigger.MANUAL, "editor1", Map.of(AiCheckJob.DOCUMENTS, DOC));
        assertEquals(JobResult.Outcome.SUCCEEDED, r.outcome(), r::toString);
        assertTrue(r.summary().contains("1 partly"), r.summary());
        String records = code("Keep fraud records for at least eight years");
        assertEquals("partly", jdbc.queryForObject("select ai_check from obligation where code = ?", String.class, records));
        JsonNode item = get("/api/admin/review/items/" + records, "editor1");
        assertEquals("partly", item.at("/aiCheck/verdict").asText());
        assertTrue(item.get("riskReasons").toString().contains("ai_checker_partly"));
        JsonNode policy = get("/api/admin/review/items/" + code(POLICY.title()), "editor1");
        assertEquals("supports", policy.at("/aiCheck/verdict").asText());
        assertEquals("AUTO_CHECKED", policy.at("/sourceTag/kind").asText(), "\"supports\" changes nothing");
        assertEquals(1, get("/api/admin/obligations/" + records + "/history", "editor1").get("aiChecks").size());
        assertTrue(jdbc.queryForObject("select count(*) from ai_run where job = 'ai-check'", Integer.class) > 0, "budget counts it");

        JobResult again = jobs.runAndWait(AiCheckJob.ID, Trigger.MANUAL, "editor1", Map.of(AiCheckJob.DOCUMENTS, DOC));
        assertTrue(again.summary().contains("unchanged since last asked"), again.summary());
        mvc.perform(post("/api/admin/jobs/" + AiCheckJob.ID + "/run").param("shadow", "true").with(user("editor1")).with(csrf()))
                .andExpect(status().isBadRequest());
    }

    // ---------- C10, C11: reports ----------

    @Test
    @Order(8)
    void aReaderFollowsTheirReportAndTheirContactIsMaskedRevealedOnceAndDeletedLater() throws Exception {
        String policy = code(POLICY.title());
        JsonNode receipt = read(mvc.perform(post("/api/reports").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                Map.of("obligationCode", policy, "message", "The policy needs the Board every year.", "contact", "98765 43210",
                        "type", "meaning_changed")))).andExpect(status().isAccepted()));
        String token = receipt.get("token").asText();
        mvc.perform(post("/api/reports").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                Map.of("obligationCode", policy, "message", "The policy needs the Board every year.", "type", "rude"))))
                .andExpect(status().isBadRequest());

        JsonNode tracked = read(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/reports/" + token))
                .andExpect(status().isOk()));
        assertEquals("received", tracked.get("status").asText());
        assertEquals("The meaning changed", tracked.get("typeLabel").asText());
        assertFalse(tracked.has("message"));
        assertFalse(tracked.toString().contains("43210"), "never the contact");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/reports/" + "x".repeat(43)))
                .andExpect(status().isNotFound());

        JsonNode item = get("/api/admin/review/items/" + policy, "editor1");
        assertEquals("reports", item.get("riskGroup").asText(), "an open report comes first");

        long id = jdbc.queryForObject("select id from error_report where token = ?", Long.class, token);
        JsonNode listed = get("/api/admin/reports?type=meaning_changed", "editor1");
        assertEquals("******3210", listed.at("/items/0/contactMasked").asText());
        mvc.perform(put("/api/admin/reports/" + id).with(user("editor1")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"being_checked\",\"note\":\"An editor is reading paragraph 1.\"}")).andExpect(status().isOk());
        assertEquals("An editor is reading paragraph 1.", read(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/reports/" + token))).get("statusNote").asText());

        JsonNode revealed = read(mvc.perform(post("/api/admin/reports/" + id + "/contact/reveal").with(user("editor1")).with(csrf()))
                .andExpect(status().isOk()));
        assertEquals("98765 43210", revealed.get("contact").asText());
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_log where action = 'reveal_contact' and entity_id = ?", Integer.class,
                String.valueOf(id)));

        JsonNode closed = read(mvc.perform(put("/api/admin/reports/" + id).with(user("editor1")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"fixed\"}")).andExpect(status().isOk()));
        assertTrue(closed.get("contactDeleteAfter").isTextual());
        assertTrue(closed.get("closedAt").isTextual());
        jdbc.update("update report_contact set delete_after = current_date - 1 where report_id = ?", id);
        JobResult deleted = jobs.runAndWait(DeleteReportContactsJob.ID, Trigger.MANUAL, "editor1", Map.of());
        assertEquals("1 contact deleted.", deleted.summary());
        assertEquals(0, jdbc.queryForObject("select count(*) from report_contact where report_id = ?", Integer.class, id));
        mvc.perform(post("/api/admin/reports/" + id + "/contact/reveal").with(user("editor1")).with(csrf())).andExpect(status().isNotFound());
    }

    // ---------- C12 ----------

    @Test
    @Order(9)
    void theTermsVersionIsPublic() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/terms")).andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(com.eqomply.rbisimplify.common.TermsOfUse.VERSION))
                .andExpect(jsonPath("$.path").value("/terms"));
    }
    // ---------- review fixes: a merge that takes a high-risk duty away ----------

    @Test
    @Order(10)
    void mergingAHighRiskDutyAwayWaitsForASecondCheckAndAFailBringsItBack() throws Exception {
        String report = code(REPORT.title()), policy = code(POLICY.title());
        jdbc.update("""
                update obligation set second_check = null, second_check_reason = null, second_check_from = null, second_check_at = null,
                       review_state = 'unchecked', reviewed_by = null, reviewed_at = null where code in (?, ?)""", report, policy);
        String p2 = "select disposition from duty_sentence where sentence = ? and document_id = (select id from document where code = ?)";
        jdbc.update("update duty_sentence set disposition = 'covered', obligation_code = ?, decided_by = 'rules' where sentence = ?", report, P2);

        JsonNode merged = read(verdict(policy, "editor1", Map.of("verdict", "merge", "reasonCode", "two_duties_in_one",
                "mergeWith", List.of(report))).andExpect(status().isOk()));
        assertEquals("pending", merged.get("secondCheck").asText(), "a high-risk duty left the register on one editor's word");
        assertTrue(merged.get("message").asText().contains("high-risk"), merged.get("message").asText());
        assertEquals("merged", jdbc.queryForObject("select retired_reason from obligation where code = ?", String.class, report));
        assertEquals("open", jdbc.queryForObject(p2, String.class, P2, DOC), "scanned again after the verdict: no live duty covers it now");

        JsonNode failed = read(verdict(policy, "editor2", Map.of("verdict", "second_check_fail", "reasonCode", "two_duties_in_one",
                "note", "Two different duties.")).andExpect(status().isOk()));
        assertTrue(failed.get("message").asText().contains(report), failed.get("message").asText());
        assertNull(jdbc.queryForObject("select retired_at from obligation where code = ?", java.sql.Timestamp.class, report), "the merged duty is back");
        assertNull(jdbc.queryForObject("select retired_reason from obligation where code = ?", String.class, report));
        assertEquals(0, jdbc.queryForObject("select count(*) from obligation_rejection where obligation_code = ? and withdrawn_at is null",
                Integer.class, report), "no longer remembered as taken out");
        JsonNode history = get("/api/admin/obligations/" + report + "/history", "editor1");
        assertEquals("take_back", history.at("/items/0/verdict").asText());
        assertEquals("editor2", history.at("/items/0/actor").asText());
        assertEquals("covered", jdbc.queryForObject(p2, String.class, P2, DOC), "covered again once the duty is back");
    }
}
