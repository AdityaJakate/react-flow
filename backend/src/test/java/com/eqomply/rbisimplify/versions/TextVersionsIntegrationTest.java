package com.eqomply.rbisimplify.versions;

import com.eqomply.rbisimplify.digest.Digest;
import com.eqomply.rbisimplify.digest.DigestComposer;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.document.ParagraphVersionsChanged;
import com.eqomply.rbisimplify.ingest.rbi.RbiImportService;
import com.eqomply.rbisimplify.ingest.rbi.RbiPageParser;
import com.eqomply.rbisimplify.jobs.ApplyAmendmentsJob;
import com.eqomply.rbisimplify.jobs.JobResult;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import com.eqomply.rbisimplify.jobs.JobRunner;
import com.eqomply.rbisimplify.obligation.ObligationChangeLog;
import com.eqomply.rbisimplify.obligation.QuoteSpan;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * E3, E4 and E6 end to end on a fresh install: the first version of every paragraph, an amendment applied to its
 * parent (new versions, a paragraph deleted and one inserted, a failed operation recorded, duties placed again, sent
 * back to check with a review row, or retired with where they went), the as-on reading, the admin endpoints, a new
 * reading of RBI's page, successors of a superseded document, the changes CSV, cancelled calendar events and the
 * weekly email. TEST DATA: every document, paragraph and amendment sentence here was written for this test in RBI's
 * style; none is quoted from a real RBI document.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only",
        "app.amendments.cron=-"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class TextVersionsIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final String PARENT = "md-tv-fraud", AMENDMENT = "nt-tv-amend", OLD = "mc-tv-old";
    static final LocalDate ISSUED = LocalDate.of(2024, 1, 1), AMENDED_ON = LocalDate.of(2026, 6, 1);

    static final String P1 = "These Directions shall be called the Fraud Directions (TEST DATA).";
    static final String S1 = "Every NBFC shall report a fraud to the Reserve Bank within fifteen days of its detection.";
    static final String PROVISO = "Provided that a Base Layer NBFC may report quarterly.";
    static final String P52 = S1 + "\n" + PROVISO;
    static final String P8 = "Every NBFC shall train its staff every year.";
    static final String P9 = "Every NBFC shall keep a log of frauds.";

    /** Paragraph version changes as listeners see them, after commit. */
    static final List<ParagraphVersionsChanged> EVENTS = new CopyOnWriteArrayList<>();

    @TestConfiguration
    static class Listen {
        @Bean
        Object versionListener() {
            return new Object() {
                @EventListener
                public void on(ParagraphVersionsChanged e) { EVENTS.add(e); }
            };
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JobRunner jobs;
    @Autowired ObjectMapper json;
    @Autowired TransactionTemplate tx;
    @Autowired DocumentRepository documents;
    @Autowired ObligationChangeLog changeLog;
    @Autowired RbiImportService importer;
    @Autowired CurrentText currentText;
    @Autowired DigestComposer digest;

    static long parentId;

    @BeforeEach
    void loadOnce() {
        if (jdbc.queryForObject("select count(*) from document where code = ?", Integer.class, PARENT) > 0) return;
        parentId = jdbc.queryForObject("""
                insert into document (regulator_id, code, doc_type, title, short_title, issued_on, effective_on, text_status, text_fetched_at, published)
                select id, ?, 'Master Direction', 'Master Direction - Fraud Directions (TEST DATA)', 'Fraud Directions (TEST DATA)', ?, ?, 'Loaded',
                       timestamp '2024-02-01 10:00:00', true
                  from regulator where code = 'RBI' returning id""", Long.class, PARENT, ISSUED, ISSUED);
        long c1 = chapter(parentId, "c1", "Chapter I - Preliminary", 1);
        long c2 = chapter(parentId, "c2", "Chapter II - Reporting", 2);
        para(parentId, c1, "1", P1, 1);
        para(parentId, c2, "5.2", P52, 1);
        para(parentId, c2, "8", P8, 2);
        para(parentId, c2, "9", P9, 3);

        long amendment = jdbc.queryForObject("""
                insert into document (regulator_id, code, doc_type, title, issued_on, effective_on, text_status, published)
                select id, ?, 'Amendment', 'Amendment to the Fraud Directions (TEST DATA)', ?, ?, 'Loaded', true
                  from regulator where code = 'RBI' returning id""", Long.class, AMENDMENT, AMENDED_ON, AMENDED_ON);
        long ac = chapter(amendment, "c1", "Text", 1);
        para(amendment, ac, "1", "In exercise of the powers conferred by the Act, the Reserve Bank hereby amends the Fraud Directions (TEST DATA) as follows.", 1);
        para(amendment, ac, "2", "In paragraph 5.2, for the words “fifteen days”, the words “seven days” shall be substituted.", 2);
        para(amendment, ac, "3", "Paragraph 9 shall be deleted.", 3);
        para(amendment, ac, "4", "After paragraph 8, the following paragraph 8A shall be inserted: “8A. Every NBFC shall test its fraud controls every year.”", 4);
        para(amendment, ac, "5", "In paragraph 14, the words “every year” shall be deleted.", 5);
        para(amendment, ac, "6", "These amendments shall come into force with immediate effect.", 6);
        jdbc.update("insert into document_link (from_doc_id, to_doc_id, relation) values (?, ?, 'Changes')", amendment, parentId);

        // The parent's duties: checked lines on 5.2 (its first sentence and its proviso), 8 (an editor's) and 9.
        duty("ai-tv-1", parentId, "5.2", "Report frauds to RBI within fifteen days", S1, P52, "ai", true, null);
        duty("ai-tv-2", parentId, "5.2", "Base Layer NBFCs may report quarterly", PROVISO, P52, "ai", true, null);
        duty("ed-tv-3", parentId, "8", "Train staff on fraud every year", P8, P8, "editor", true, null);
        duty("ai-tv-4", parentId, "9", "Keep a log of frauds", P9, P9, "ai", true, null);

        // An older circular superseded by the parent: one duty carried into ed-tv-3, one nobody can place.
        long old = jdbc.queryForObject("""
                insert into document (regulator_id, code, doc_type, title, issued_on, effective_on, end_kind, ended_on, ended_by_id, published)
                select id, ?, 'Master Circular', 'Master Circular - Frauds (TEST DATA)', date '2015-07-01', date '2015-07-01', 'Superseded',
                       date '2026-04-01', ?, true from regulator where code = 'RBI' returning id""", Long.class, OLD, parentId);
        duty("mc-tv-1", old, "3", "Train staff on fraud every year", P8, null, "editor", true, LocalDate.of(2027, 3, 31));
        duty("mc-tv-2", old, "4", "Publish a fraud register on the website", null, null, "editor", true, null);
        tx.executeWithoutResult(s -> changeLog.retireForEndedDocument(documents.findByCode(OLD).orElseThrow(), "editor1"));
        jdbc.update("update document set summary = '[]'::jsonb where code in (?, ?, ?)", PARENT, AMENDMENT, OLD);
    }

    private long chapter(long doc, String code, String name, int sort) {
        return jdbc.queryForObject("insert into chapter (document_id, code, name, sort_order) values (?, ?, ?, ?) returning id", Long.class,
                doc, code, name, sort);
    }

    private void para(long doc, long chapter, String no, String body, int sort) {
        jdbc.update("insert into paragraph (chapter_id, document_id, no, body, sort_order) values (?, ?, ?, ?, ?)", chapter, doc, no, body, sort);
    }

    /** A checked duty with its quote placed in {@code body} (or no placing when {@code body} is null). */
    private void duty(String code, long doc, String para, String title, String quote, String body, String source, boolean checked, LocalDate dueOn) {
        QuoteSpan span = body == null || quote == null ? null : QuoteSpan.find(body, quote);
        jdbc.update("""
                insert into obligation (code, document_id, para, title, quote, source, review_state, reviewed_by, reviewed_at, quote_verified,
                                        quote_start, quote_end, quote_para, quote_source_sha, quote_anchor, due_kind, due_on, sort_order,
                                        check_sentence_found, check_facts_match, check_meaning_kept, check_due_read)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, true, true, true, true)""",
                code, doc, para, title, quote, source, checked ? "reviewed" : "unchecked", checked ? "asha" : null,
                checked ? java.sql.Timestamp.from(Instant.parse("2026-01-10T06:00:00Z")) : null, quote != null,
                span == null ? null : span.start(), span == null ? null : span.end(), span == null ? null : para,
                span == null ? null : QuoteSpan.sha(body), span == null ? null : "paragraph", dueOn == null ? "undated" : "fixed", dueOn);
    }

    private JsonNode read(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private ResultActions asEditor(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder b) throws Exception {
        return mvc.perform(b.with(user("editor1").roles("ADMIN")).with(csrf()));
    }

    private String review(String code) {
        return jdbc.queryForObject("select review_state from obligation where code = ?", String.class, code);
    }

    // ---------- E3 first versions ----------

    @Test
    @Order(1)
    void everyParagraphGetsItsFirstVersion() {
        assertEquals(List.of(), jdbc.queryForList("select distinct d.code from paragraph p join document d on d.id = p.document_id where not exists "
                + "(select 1 from paragraph_version v where v.paragraph_id = p.id) and d.code <> ? and d.code <> ?", String.class, PARENT, AMENDMENT),
                "seeded paragraphs got versions at start-up");
        // The parent was stored after start-up, as an import would: the job's first step gives it versions.
        jdbc.update("delete from paragraph_version where document_id = ?", parentId);
        JobResult r = jobs.runAndWait(ApplyAmendmentsJob.ID, Trigger.MANUAL, "editor1", Map.of(ApplyAmendmentsJob.DOCUMENTS, "nt-none-yet"));
        assertEquals(JobResult.Outcome.FAILED, r.outcome(), "an unknown amendment code fails the run: " + r);
        tx.executeWithoutResult(s -> new com.eqomply.rbisimplify.document.ParagraphVersions(jdbc).ensure(parentId));
        List<Map<String, Object>> vs = jdbc.queryForList("""
                select address, made_by, valid_from, valid_to, sha, body from paragraph_version where document_id = ? order by chapter_sort, sort_order""", parentId);
        assertEquals(List.of("c1/1", "c2/5.2", "c2/8", "c2/9"), vs.stream().map(v -> v.get("address")).toList());
        for (Map<String, Object> v : vs) {
            assertEquals("import", v.get("made_by"));
            assertEquals(java.sql.Date.valueOf(ISSUED), v.get("valid_from"));
            assertNull(v.get("valid_to"));
            assertEquals(QuoteSpan.sha((String) v.get("body")), v.get("sha"), "the database's SHA is the Java one");
        }
    }

    // ---------- E4 applying the amendment ----------

    @Test
    @Order(2)
    void anAmendmentIsAppliedEndToEnd() throws Exception {
        EVENTS.clear();
        JobResult r = jobs.runAndWait(ApplyAmendmentsJob.ID, Trigger.MANUAL, "editor1", Map.of(ApplyAmendmentsJob.DOCUMENTS, AMENDMENT));
        assertEquals(JobResult.Outcome.SUCCEEDED, r.outcome(), String.valueOf(r));
        assertEquals(3, ((Number) r.details().get("applied")).intValue(), r.details().toString());
        assertEquals(1, ((Number) r.details().get("failed")).intValue());

        List<Map<String, Object>> ops = jdbc.queryForList("""
                select aa.op_index, aa.status, aa.reason, aa.effective_on, aa.operation->>'kind' as kind from amendment_application aa
                  join document d on d.id = aa.amendment_document_id where d.code = ? order by aa.op_index""", AMENDMENT);
        assertEquals(List.of("substitute_words", "delete_part", "insert_paragraph", "delete_words"), ops.stream().map(o -> o.get("kind")).toList());
        assertEquals(List.of("applied", "applied", "applied", "failed"), ops.stream().map(o -> o.get("status")).toList());
        assertEquals("There is no para 14 in Fraud Directions (TEST DATA) as it stood on 1 Jun 2026.", ops.get(3).get("reason"));
        assertEquals(java.sql.Date.valueOf(AMENDED_ON), ops.get(0).get("effective_on"), "with immediate effect: the amendment's issue date");

        // Versions: the old text stays, closed on the day; the new one is the amendment's.
        List<Map<String, Object>> v52 = jdbc.queryForList("""
                select body, valid_from, valid_to, made_by, closed_by from paragraph_version where document_id = ? and address = 'c2/5.2'
                 order by valid_from""", parentId);
        assertEquals(2, v52.size());
        assertEquals(P52, v52.get(0).get("body"), "RBI's earlier text is never overwritten");
        assertEquals(java.sql.Date.valueOf(AMENDED_ON), v52.get(0).get("valid_to"));
        assertEquals("amendment:" + AMENDMENT, v52.get(0).get("closed_by"));
        assertEquals("amendment:" + AMENDMENT, v52.get(1).get("made_by"));
        assertTrue(((String) v52.get(1).get("body")).contains("within seven days"));
        // The stored paragraphs are today's text: 9 is gone, 8A comes after 8.
        assertEquals(List.of("1", "5.2", "8", "8A"), jdbc.queryForList("""
                select p.no from paragraph p join chapter c on c.id = p.chapter_id where p.document_id = ? order by c.sort_order, p.sort_order""",
                String.class, parentId));
        assertTrue(jdbc.queryForObject("select body from paragraph where document_id = ? and no = '5.2'", String.class, parentId).contains("seven days"));

        // Duties: the changed sentence goes back to check with a review row; the proviso's is placed again and stays checked.
        assertEquals("unchecked", review("ai-tv-1"));
        assertEquals("amendment_applied", jdbc.queryForObject("select reopened_reason from obligation where code = 'ai-tv-1'", String.class));
        Map<String, Object> row = jdbc.queryForMap("select verdict, reason_code, actor, note from obligation_review where obligation_code = 'ai-tv-1' order by id desc limit 1");
        assertEquals("reopen", row.get("verdict"));
        assertEquals("amendment_applied", row.get("reason_code"));
        assertEquals("amendment:" + AMENDMENT, row.get("actor"));
        assertTrue(((String) row.get("note")).startsWith("Para 5.2 changed from 1 Jun 2026 (amendment " + AMENDMENT + ")"), (String) row.get("note"));
        assertNull(jdbc.queryForObject("select quote_start from obligation where code = 'ai-tv-1'", Integer.class), "its placing no longer holds");
        assertEquals("reviewed", review("ai-tv-2"));
        String newBody = jdbc.queryForObject("select body from paragraph where document_id = ? and no = '5.2'", String.class, parentId);
        assertEquals(QuoteSpan.sha(newBody), jdbc.queryForObject("select quote_source_sha from obligation where code = 'ai-tv-2'", String.class),
                "placed again on the new text");
        assertEquals("reviewed", review("ed-tv-3"), "para 8 didn't change");
        // The deleted paragraph's duty is retired from the amendment's day, and RBI dropped it.
        Map<String, Object> gone = jdbc.queryForMap("select retired_at, retired_reason from obligation where code = 'ai-tv-4'");
        assertNotNull(gone.get("retired_at"));
        assertEquals("amended", gone.get("retired_reason"));
        Map<String, Object> s = jdbc.queryForMap("select kind, successor_code, cause, effective_on, decided_by from obligation_successor where retired_code = 'ai-tv-4'");
        assertEquals("dropped_by_rbi", s.get("kind"));
        assertEquals("paragraph_deleted", s.get("cause"));
        assertEquals(java.sql.Date.valueOf(AMENDED_ON), s.get("effective_on"));
        assertEquals(java.sql.Date.valueOf(AMENDED_ON), jdbc.queryForObject("""
                select c.effective_from from obligation_change c join obligation o on o.id = c.obligation_id
                 where o.code = 'ai-tv-4' and c.kind = 'retired'""", java.sql.Date.class), "the register's change log says from when");

        // One event after commit, with what changed.
        assertEquals(1, EVENTS.size(), EVENTS.toString());
        assertEquals("carried_into", jdbc.queryForObject("select kind from obligation_successor where retired_code = 'mc-tv-1'", String.class),
                "the superseded circular's duty has the same RBI sentence as ed-tv-3");
        ParagraphVersionsChanged e = EVENTS.get(0);
        assertEquals(PARENT, e.documentCode());
        assertEquals("amendment:" + AMENDMENT, e.cause());
        Map<String, String> kinds = new TreeMap<>();
        e.changes().forEach(c -> kinds.put(c.address(), c.kind()));
        assertEquals(Map.of("c2/5.2", "changed", "c2/9", "deleted", "c2/8A", "inserted"), kinds);

        // Again: nothing more is written.
        int versions = jdbc.queryForObject("select count(*) from paragraph_version where document_id = ?", Integer.class, parentId);
        int reviews = jdbc.queryForObject("select count(*) from obligation_review", Integer.class);
        JobResult again = jobs.runAndWait(ApplyAmendmentsJob.ID, Trigger.MANUAL, "editor1", Map.of(ApplyAmendmentsJob.DOCUMENTS, AMENDMENT));
        assertEquals(0, ((Number) again.details().get("applied")).intValue());
        assertEquals(versions, jdbc.queryForObject("select count(*) from paragraph_version where document_id = ?", Integer.class, parentId));
        assertEquals(reviews, jdbc.queryForObject("select count(*) from obligation_review", Integer.class));
        assertEquals(1, EVENTS.size());
    }

    // ---------- E3 as-on reading ----------

    @Test
    @Order(3)
    void theTextAsOnADayAndToday() throws Exception {
        JsonNode before = read(mvc.perform(get("/api/documents/" + PARENT).param("asOn", "2026-03-31")).andExpect(status().isOk()));
        Map<String, JsonNode> paras = paragraphs(before);
        assertEquals(Set.of("1", "5.2", "8", "9"), paras.keySet(), "8A wasn't in force yet");
        assertEquals(P52, paras.get("5.2").get("text").asText());
        assertEquals("changed", paras.get("5.2").at("/changedSince/kind").asText());
        assertEquals("amendment", paras.get("5.2").at("/changedSince/by").asText());
        assertEquals(AMENDMENT, paras.get("5.2").at("/changedSince/amendmentCode").asText());
        assertEquals("Amendment to the Fraud Directions (TEST DATA)", paras.get("5.2").at("/changedSince/amendmentTitle").asText());
        assertEquals("2026-06-01", paras.get("5.2").at("/changedSince/on").asText());
        assertEquals("2026-06-01", paras.get("9").get("deletedOn").asText());
        assertEquals("deleted", paras.get("9").at("/changedSince/kind").asText());
        assertEquals("import", paras.get("5.2").at("/version/madeBy").asText());
        assertEquals("2026-06-01", paras.get("5.2").at("/version/validTo").asText());
        assertFalse(paras.get("8").has("changedSince"));
        JsonNode asOn = before.get("asOn");
        assertTrue(asOn.get("textAsOn").asBoolean());
        assertEquals(1, asOn.get("changedSince").asInt());
        assertEquals(1, asOn.get("deletedSince").asInt());
        assertEquals(1, asOn.get("insertedSince").asInt());
        assertEquals("2024-01-01", asOn.get("textFrom").asText());

        JsonNode longAgo = read(mvc.perform(get("/api/documents/" + PARENT).param("asOn", "2023-06-30")));
        Map<String, JsonNode> first = paragraphs(longAgo);
        assertEquals(Set.of("1", "5.2", "8", "9"), first.keySet(), "before the text we hold: the earliest text we hold");
        assertFalse(first.get("5.2").get("inForceOnDate").asBoolean(), "marked not in force on that day");
        assertEquals(P52, first.get("5.2").get("text").asText());

        JsonNode now = read(mvc.perform(get("/api/documents/" + PARENT)));
        Map<String, JsonNode> current = paragraphs(now);
        assertEquals(Set.of("1", "5.2", "8", "8A"), current.keySet());
        assertTrue(current.get("5.2").get("text").asText().contains("seven days"));
        assertEquals("amendment", current.get("5.2").at("/version/madeBy").asText());
        assertEquals(2, current.get("5.2").at("/version/versions").asInt());
        assertEquals("c2/5.2", current.get("5.2").get("address").asText());
        assertFalse(current.get("5.2").has("changedSince"), "the current view shows the current text only");
        assertFalse(now.get("asOn").get("textAsOn").asBoolean());
        JsonNode retired = now.get("retiredObligations");
        assertEquals(1, retired.size());
        assertEquals("ai-tv-4", retired.get(0).get("code").asText());
        assertEquals("Dropped by RBI on 1 Jun 2026", retired.at("/0/successor/line").asText());
        assertEquals("unchecked".equals(review("ai-tv-1")) ? "amendment_applied" : null,
                obligation(now, "ai-tv-1").get("reopenedReason").asText());
        assertEquals("AI_UNCHECKED", obligation(now, "ai-tv-1").at("/sourceTag/kind").asText(), "its label dropped");

        JsonNode history = read(mvc.perform(get("/api/documents/" + PARENT + "/paragraphs/history").param("address", "c2/5.2")).andExpect(status().isOk()));
        assertEquals(2, history.get("versions").size());
        assertEquals("import", history.at("/versions/0/madeBy").asText());
        assertEquals(AMENDMENT, history.at("/versions/1/amendmentCode").asText());
        mvc.perform(get("/api/documents/" + PARENT + "/paragraphs/history").param("address", "c9/99")).andExpect(status().isNotFound());
        mvc.perform(get("/api/documents/" + PARENT).param("asOn", "31-03-2026")).andExpect(status().isBadRequest());
    }

    private static Map<String, JsonNode> paragraphs(JsonNode detail) {
        Map<String, JsonNode> out = new LinkedHashMap<>();
        detail.get("chapters").forEach(c -> c.get("paragraphs").forEach(p -> out.put(p.get("no").asText(), p)));
        return out;
    }

    private static JsonNode obligation(JsonNode detail, String code) {
        for (JsonNode o : detail.get("obligations")) if (o.get("code").asText().equals(code)) return o;
        throw new AssertionError("no " + code);
    }

    // ---------- E4 admin ----------

    @Test
    @Order(4)
    void theAdminAmendmentsPage() throws Exception {
        JsonNode failed = read(asEditor(get("/api/admin/amendments").param("status", "failed").param("amendment", AMENDMENT)).andExpect(status().isOk()));
        assertEquals(1, failed.get("items").size());
        JsonNode item = failed.at("/items/0");
        assertEquals("In para 14: delete 'every year'.", item.get("words").asText());
        assertEquals(PARENT, item.get("parentCode").asText());
        assertEquals("delete_words", item.at("/operation/kind").asText());
        assertEquals(3, failed.at("/counts/applied").asInt());
        assertEquals(1, failed.at("/counts/failed").asInt());

        JsonNode retry = read(asEditor(post("/api/admin/amendments/" + AMENDMENT + "/apply")).andExpect(status().isOk()));
        assertEquals(3, retry.get("applied").asInt());
        assertEquals(1, retry.get("failed").asInt(), "retrying changes nothing that can't be matched");
        assertEquals("3 applied, 1 failed.", retry.get("message").asText());

        asEditor(post("/api/admin/amendments/" + AMENDMENT + "/mark-manual").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        long appliedId = retry.at("/items/0/id").asLong();
        asEditor(post("/api/admin/amendments/" + AMENDMENT + "/mark-manual").contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\": \"x\", \"ids\": [" + appliedId + "]}")).andExpect(status().isConflict());
        JsonNode marked = read(asEditor(post("/api/admin/amendments/" + AMENDMENT + "/mark-manual").contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\": \"Para 14 is in the parent's annex, changed by hand.\"}")).andExpect(status().isOk()));
        assertEquals(1, marked.get("manual").asInt());
        assertEquals(0, marked.get("failed").asInt());
        assertEquals("editor1", marked.at("/items/3/decidedBy").asText());
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_log where action = 'amendment_mark_manual'", Integer.class));

        asEditor(post("/api/admin/amendments/" + PARENT + "/apply")).andExpect(status().isBadRequest());
        asEditor(post("/api/admin/amendments/nt-nothing/apply")).andExpect(status().isNotFound());
        asEditor(get("/api/admin/amendments").param("status", "done")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/amendments")).andExpect(status().isUnauthorized());
    }

    // ---------- E3 a new reading of RBI's page ----------

    @Test
    @Order(5)
    void aNewReadingOfRbisPageVersionsWhatChanged() {
        EVENTS.clear();
        String now52 = jdbc.queryForObject("select body from paragraph where document_id = ? and no = '5.2'", String.class, parentId);
        // RBI's page: para 8 now says "twice a year"; 5.2 still shows the text before the amendment (the page is behind);
        // 8A isn't on it; a new para 10 is.
        RbiPageParser.Page page = new RbiPageParser.Page("Master Direction - Fraud Directions (TEST DATA)", null, ISSUED, null, null, null, List.of(
                new RbiPageParser.Chapter("Chapter I - Preliminary", List.of(new RbiPageParser.Para("1", null, P1, List.of()))),
                new RbiPageParser.Chapter("Chapter II - Reporting", List.of(
                        new RbiPageParser.Para("5.2", null, P52, List.of()),
                        new RbiPageParser.Para("8", null, "Every NBFC shall train its staff twice a year.", List.of()),
                        new RbiPageParser.Para("10", null, "Every NBFC shall name a fraud officer.", List.of())))), List.of());
        jdbc.update("update document set text_status = 'Failed' where id = ?", parentId);
        String outcome = tx.execute(s -> importer.store(documents.findById(parentId).orElseThrow(), page));
        assertEquals("Loaded", outcome);
        CurrentText.Report r = currentText.sync(parentId);
        assertEquals(1, r.changed());
        assertEquals(1, r.inserted());
        assertEquals(0, r.deleted(), "8A is missing on the page but is not deleted");

        assertEquals(now52, jdbc.queryForObject("select body from paragraph where document_id = ? and no = '5.2'", String.class, parentId),
                "a page behind the amendment doesn't undo it");
        List<Map<String, Object>> v8 = jdbc.queryForList("select body, made_by, valid_to from paragraph_version where document_id = ? and address = 'c2/8' order by valid_from, id", parentId);
        assertEquals(2, v8.size());
        assertEquals(P8, v8.get(0).get("body"));
        assertEquals("import", v8.get(1).get("made_by"));
        assertEquals("unchecked", review("ed-tv-3"), "the editor's line goes back to check");
        Map<String, Object> row = jdbc.queryForMap("select verdict, reason_code, actor from obligation_review where obligation_code = 'ed-tv-3' order by id desc limit 1");
        assertEquals(Map.of("verdict", "reopen", "reason_code", "rbi_text_changed", "actor", "rbi-text"), row);
        // RBI's page order: 10 follows 8 there; 8A, which the page doesn't show yet, stays after them.
        assertEquals(List.of("1", "5.2", "8", "10", "8A"), jdbc.queryForList("""
                select p.no from paragraph p join chapter c on c.id = p.chapter_id where p.document_id = ? order by c.sort_order, p.sort_order""",
                String.class, parentId));
        assertEquals(1, EVENTS.size());
        assertEquals("import", EVENTS.get(0).cause());
        assertEquals(Set.of("c2/8", "c2/10"), new HashSet<>(EVENTS.get(0).addresses()));
    }

    // ---------- E6 successors ----------

    @Test
    @Order(6)
    void successorsOfASupersededDocument() throws Exception {
        Map<String, Object> carried = jdbc.queryForMap("select kind, successor_code, cause, decided_by from obligation_successor where retired_code = 'mc-tv-1'");
        assertEquals("carried_into", carried.get("kind"), "same RBI sentence as ed-tv-3");
        assertEquals("ed-tv-3", carried.get("successor_code"));
        assertEquals("document_ended", carried.get("cause"));
        JsonNode unknown = read(asEditor(get("/api/admin/successors").param("state", "unknown")).andExpect(status().isOk()));
        List<String> codes = new ArrayList<>();
        unknown.get("items").forEach(i -> codes.add(i.get("code").asText()));
        assertTrue(codes.contains("mc-tv-2"), codes.toString());
        JsonNode mc2 = null;
        for (JsonNode i : unknown.get("items")) if (i.get("code").asText().equals("mc-tv-2")) mc2 = i;
        assertEquals("Where it went isn't known yet", mc2.at("/successor/line").asText());
        assertEquals("Superseded", mc2.get("endKind").asText());

        asEditor(post("/api/admin/successors/mc-tv-2").contentType(MediaType.APPLICATION_JSON).content("{\"kind\": \"changed_in\"}"))
                .andExpect(status().isBadRequest());
        asEditor(post("/api/admin/successors/mc-tv-2").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\": \"changed_in\", \"successorCode\": \"ai-tv-4\"}")).andExpect(status().isBadRequest());
        asEditor(post("/api/admin/successors/mc-tv-2").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\": \"dropped_by_rbi\", \"successorCode\": \"ed-tv-3\"}")).andExpect(status().isBadRequest());
        asEditor(post("/api/admin/successors/ai-tv-1").contentType(MediaType.APPLICATION_JSON).content("{\"kind\": \"unknown\"}"))
                .andExpect(status().isNotFound());
        JsonNode decided = read(asEditor(post("/api/admin/successors/mc-tv-2").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\": \"changed_in\", \"successorCode\": \"ai-tv-2\", \"note\": \"Now a quarterly report.\"}")).andExpect(status().isOk()));
        assertEquals("Changed in ai-tv-2", decided.at("/successor/line").asText());
        assertEquals("editor", decided.at("/successor/decidedBy").asText());
        jobs.runAndWait(ApplyAmendmentsJob.ID, Trigger.MANUAL, "editor1", Map.of(ApplyAmendmentsJob.DOCUMENTS, AMENDMENT));
        assertEquals("changed_in", jdbc.queryForObject("select kind from obligation_successor where retired_code = 'mc-tv-2'", String.class),
                "the rules never change an editor's answer");
        assertEquals("changed_in", jdbc.queryForObject("select kind from obligation_successor where retired_code = 'mc-tv-1'", String.class),
                "RBI's text of ed-tv-3 changed since, so the rules now say changed in");

        JsonNode archive = read(mvc.perform(get("/api/view").param("archive", "true")));
        JsonNode mc1 = null, live = null;
        for (JsonNode o : archive.get("obligations")) {
            if (o.get("code").asText().equals("mc-tv-1")) mc1 = o;
            if (o.get("code").asText().equals("ai-tv-2")) live = o;
        }
        assertEquals("Changed in ed-tv-3", mc1.at("/successor/line").asText());
        assertEquals("Train staff on fraud every year", mc1.at("/successor/title").asText());
        assertFalse(live.has("successor"), "a duty that applies has no successor");
        JsonNode oldDoc = read(mvc.perform(get("/api/documents/" + OLD)));
        assertEquals("Changed in ed-tv-3", obligation(oldDoc, "mc-tv-1").at("/successor/line").asText());
    }

    // ---------- E6 the CSV, the calendar and the email ----------

    @Test
    @Order(7)
    void theChangesCsvSaysWhatReplacedEachRetiredDuty() throws Exception {
        String csv = mvc.perform(get("/api/export/changes.csv").param("since", "2020-01-01").param("scope", "all"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(csv.contains("Obligation ID,Duty,Change,Effective from,Changed on,Document,Label,Replaced by"), csv);
        assertTrue(csv.contains("mc-tv-1,Train staff on fraud every year,retired,2026-04-01"), csv);
        assertTrue(csv.contains("Changed in ed-tv-3: Train staff on fraud every year"), csv);
        assertTrue(csv.contains("Dropped by RBI on 1 Jun 2026"), csv);
        assertTrue(csv.contains("Changed in ai-tv-2: Base Layer NBFCs may report quarterly"), csv);
        mvc.perform(get("/api/export/changes.csv").param("scope", "all")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/export/changes.csv").param("since", "yesterday").param("scope", "all")).andExpect(status().isBadRequest());
    }

    @Test
    @Order(8)
    void theCalendarCancelsRetiredDutiesEvents() throws Exception {
        String ics = mvc.perform(get("/api/export/calendar.ics").param("scope", "all")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString().replace("\r\n ", "");
        int at = ics.indexOf("UID:mc-tv-1-due-20270331@rbi-simplify");
        assertTrue(at > 0, "the same UID as the event it cancels: " + ics);
        String event = ics.substring(at, ics.indexOf("END:VEVENT", at));
        assertTrue(event.contains("STATUS:CANCELLED"), event);
        assertTrue(event.contains("SUMMARY:Cancelled: Due: Train staff on fraud every year"), event);
        assertTrue(event.contains("DESCRIPTION:Changed in ed-tv-3 (Train staff on fraud every year)."), event);
    }

    @Test
    @Order(9)
    void theWeeklyEmailListsWhereRetiredDutiesWent() {
        jdbc.update("delete from duty_sentence");
        Digest d = digest.startRun().compose(json.createObjectNode(), Instant.parse("2020-01-01T00:00:00Z"), null);
        Map<String, String> lines = new HashMap<>();
        d.retired().forEach(r -> lines.put(r.title(), r.line()));
        assertEquals("Changed in ed-tv-3 (Train staff on fraud every year).", lines.get("Train staff on fraud every year"));
        assertEquals("Dropped by RBI on 1 Jun 2026.", lines.get("Keep a log of frauds"));
        var mail = com.eqomply.rbisimplify.digest.DigestEmails.digest("reader@example.com", d, "https://example.com/stop", "https://example.com/one");
        assertTrue(mail.text().contains("No longer apply, and where they went"), mail.text());
        assertTrue(mail.text().contains("Keep a log of frauds (Fraud Directions (TEST DATA)): Dropped by RBI on 1 Jun 2026."), mail.text());
    }
}
