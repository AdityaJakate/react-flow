package com.eqomply.rbisimplify.admin;

import com.eqomply.rbisimplify.review.ErrorReports;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The admin's Reports, Reviewed duties, clicks by entity type, a document's dependencies and How it works, on a fresh
 * install (every migration and the seed pack). Tests share the database, so each one makes its own rows or compares
 * with counts it reads first.
 */
@SpringBootTest(properties = {"app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false",
        "app.admin.password=test-only"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class AdminInsightsIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired ErrorReports reports;

    private JsonNode read(RequestBuilder request) throws Exception {
        return json.readTree(mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private static RequestBuilder asEditor(String url, String... params) {
        var r = get(url).with(user("editor"));
        for (int i = 0; i < params.length; i += 2) r.param(params[i], params[i + 1]);
        return r;
    }

    /** Codes of duties on the first page of the unchecked queue: live, published and in the register. */
    private List<String> uncheckedDuties(int n) throws Exception {
        List<String> out = new ArrayList<>();
        for (JsonNode item : read(asEditor("/api/admin/review/queue", "size", "100")).get("items")) {
            if (item.get("reportsTotal").asInt() == 0) out.add(item.get("code").asText());
            if (out.size() == n) break;
        }
        assertEquals(n, out.size());
        return out;
    }

    private void review(String code) throws Exception {
        mvc.perform(post("/api/admin/obligations/" + code + "/review").with(user("editor")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"reviewed\":true}")).andExpect(status().isOk());
    }

    private static List<String> codes(JsonNode page) {
        List<String> out = new ArrayList<>();
        page.get("items").forEach(i -> out.add(i.get("code").asText()));
        return out;
    }

    // ---------- 1. Reports ----------

    @Test
    void reportsListShowsTheDutysDocumentAndCountsBothStates() throws Exception {
        List<String> duties = uncheckedDuties(2);
        reports.submit(duties.get(0), "The date in this duty is wrong.", null);
        reports.submit(duties.get(1), "This duty is not in the paragraph it cites.", "asha@example.com");
        long doneId = jdbc.queryForObject("select max(id) from error_report", Long.class);
        mvc.perform(put("/api/admin/reports/" + doneId).with(user("editor")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"done\"}")).andExpect(status().isOk());
        review(duties.get(0));

        long fresh = jdbc.queryForObject("select count(*) from error_report where status in ('received', 'being_checked')", Long.class);
        long done = jdbc.queryForObject("select count(*) from error_report where status in ('fixed', 'no_change')", Long.class);
        JsonNode all = read(asEditor("/api/admin/reports", "status", "all", "size", "200"));
        assertEquals(fresh + done, all.get("total").asLong());
        assertEquals(fresh, all.at("/counts/new").asLong());
        assertEquals(done, all.at("/counts/done").asLong());

        JsonNode newest = all.at("/items/0");
        assertEquals(duties.get(1), newest.get("obligationCode").asText());
        assertEquals("no_change", newest.get("status").asText(), "the older \"done\" closes it as checked, no change");
        assertTrue(newest.get("hasContact").asBoolean());
        assertEquals("a***@example.com", newest.get("contactMasked").asText());
        assertFalse(newest.has("contact"), "the contact itself is never listed");
        assertTrue(newest.get("contactDeleteAfter").isTextual(), "closed: its contact goes 90 days later");
        assertFalse(newest.get("reviewed").asBoolean());
        String[] doc = jdbc.queryForObject("""
                select d.code, coalesce(d.short_title, d.title) from obligation o join document d on d.id = o.document_id where o.code = ?""",
                (rs, i) -> new String[]{rs.getString(1), rs.getString(2)}, duties.get(1));
        assertEquals(doc[0], newest.get("documentCode").asText());
        assertEquals(doc[1], newest.get("documentTitle").asText());
        JsonNode reviewed = all.at("/items/1");
        assertEquals(duties.get(0), reviewed.get("obligationCode").asText());
        assertTrue(reviewed.get("reviewed").asBoolean(), "its duty is reviewed, so the link opens the Reviewed view");
        assertFalse(reviewed.get("hasContact").asBoolean(), "no contact given");
        assertTrue(reviewed.has("contactMasked") && reviewed.get("contactMasked").isNull(), "null, not left out");

        JsonNode onlyNew = read(asEditor("/api/admin/reports"));
        assertEquals(fresh, onlyNew.get("total").asLong());
        onlyNew.get("items").forEach(i -> assertTrue(List.of("received", "being_checked").contains(i.get("status").asText())));
        assertEquals(done, read(asEditor("/api/admin/reports", "status", "done")).get("total").asLong());

        mvc.perform(asEditor("/api/admin/reports", "status", "maybe")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/reports/" + doneId).with(user("editor")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"all\"}")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/reports").param("status", "all")).andExpect(status().isUnauthorized());
    }

    // ---------- 2. Review queue ----------

    @Test
    void onlyDutiesWithReportsAcrossTheWholeQueueInBothStates() throws Exception {
        List<String> duties = uncheckedDuties(3);
        String stillUnchecked = duties.get(0), reviewedOne = duties.get(1), noReports = duties.get(2);
        reports.submit(stillUnchecked, "The date in this duty is wrong.", null);
        reports.submit(reviewedOne, "The date in this duty is wrong.", null);
        review(reviewedOne);

        JsonNode unchecked = read(asEditor("/api/admin/review/queue", "withReports", "true", "size", "100"));
        assertTrue(codes(unchecked).contains(stillUnchecked));
        assertFalse(codes(unchecked).contains(noReports));
        assertFalse(codes(unchecked).contains(reviewedOne));
        unchecked.get("items").forEach(i -> assertTrue(i.get("reportsTotal").asInt() > 0));
        assertEquals(unchecked.get("items").size(), unchecked.get("total").asInt(), "total counts the filtered set");

        JsonNode reviewed = read(asEditor("/api/admin/review/queue", "state", "reviewed", "withReports", "true", "size", "100"));
        assertTrue(codes(reviewed).contains(reviewedOne));
        assertFalse(codes(reviewed).contains(stillUnchecked));

        // A page of one still knows how many there are.
        JsonNode first = read(asEditor("/api/admin/review/queue", "withReports", "true", "size", "1"));
        assertEquals(unchecked.get("total").asInt(), first.get("total").asInt());
    }

    @Test
    void reviewedDutiesComeNewestReviewFirstAndOpenByCode() throws Exception {
        List<String> duties = uncheckedDuties(2);
        String older = duties.get(0), newer = duties.get(1);
        jdbc.update("update obligation set review_state = 'reviewed', reviewed_by = 'editor', reviewed_at = now() + interval '1 day' where code = ?", older);
        jdbc.update("update obligation set review_state = 'reviewed', reviewed_by = 'editor', reviewed_at = now() + interval '2 days' where code = ?", newer);

        List<String> page = codes(read(asEditor("/api/admin/review/queue", "state", "reviewed", "size", "2")));
        assertEquals(List.of(newer, older), page);
        mvc.perform(asEditor("/api/admin/review/items/" + older)).andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewState").value("reviewed"))
                .andExpect(jsonPath("$.reviewedBy").value("editor"))
                .andExpect(jsonPath("$.reviewedAt").exists());
        mvc.perform(asEditor("/api/admin/review/items/no-such-duty")).andExpect(status().isNotFound());
    }

    // ---------- 3. Clicks by entity type ----------

    @Test
    void aVisitorsClickIsCountedUnderTheEntityTypeTheyPicked() throws Exception {
        String code = jdbc.queryForObject("select code from document where published order by code limit 1", String.class);
        for (String type : List.of("\"NBFC\"", "\"NBFC\"", "\"XYZ\"")) {
            mvc.perform(post("/api/activity").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                    {"action": "OPEN_DOCUMENT", "documentCode": "%s", "firstToday": true, "entityType": %s}""".formatted(code, type)))
                    .andExpect(status().isNoContent());
        }
        JsonNode table = read(asEditor("/api/admin/activity/entity-types"));
        assertEquals(List.of(1, 7, 30, 90, 0), json.convertValue(table.get("periods"), List.class));
        JsonNode nbfc = null, notPicked = null;
        for (JsonNode row : table.get("rows")) {
            if ("NBFC".equals(row.get("entityType").asText(null))) nbfc = row;
            if (row.get("entityType").isNull()) notPicked = row;
        }
        assertNotNull(nbfc);
        assertNotNull(notPicked, "an unknown type counts as not picked");
        assertEquals("Not picked yet", notPicked.get("name").asText());
        assertTrue(nbfc.at("/people/0").asLong() >= 2);
        assertEquals(5, nbfc.get("people").size());

        JsonNode narrowed = read(asEditor("/api/admin/activity", "days", "0", "entityType", "NBFC"));
        assertTrue(narrowed.get("documents").size() >= 1);
        mvc.perform(asEditor("/api/admin/activity", "entityType", "XYZ")).andExpect(status().isBadRequest());
        mvc.perform(asEditor("/api/admin/activity", "days", "400")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/activity/entity-types")).andExpect(status().isUnauthorized());
    }

    // ---------- 4. Document dependencies ----------

    /** Every foreign key to a document or a duty: table.column and what deleting does (c cascade, n set null). */
    static final Set<String> KNOWN_KEYS = new TreeSet<>(List.of(
            "chapter.document_id c", "circular_crosswalk.to_document_id n", "comparison.document_id c", "document.ended_by_id n",
            "document_link.from_doc_id c", "document_link.to_doc_id c", "document_version.document_id c", "faq_link.document_id c",
            "inbox_item.document_id n", "obligation.document_id c", "obligation.retired_by_doc_id n", "obligation_change.document_id c",
            "paragraph.document_id c", "penalty.document_id n", "rbi_return.due_doc_id n",
            "error_report.obligation_code c", "obligation_change.obligation_id c", "obligation_return.obligation_id c",
            "ai_run.document_id c", "obligation_candidate.document_id c", "obligation_review.obligation_code c",
            "obligation_audit.obligation_code c", "obligation_check.obligation_code c", "obligation_rejection.document_id c",
            "duty_sentence.document_id c", "paragraph_version.document_id c", "amendment_application.amendment_document_id c",
            "amendment_application.parent_document_id c", "obligation_successor.retired_code c", "obligation_successor.successor_code n",
            "obligation_successor.cause_document_id n", "defined_term.document_id c", "obligation_term.obligation_code c",
            "obligation_carve_out.obligation_code c", "obligation_carve_out.document_id c", "document_annex.document_id c"));

    @Test
    void everyForeignKeyToADocumentOrDutyIsCountedInDependencies() {
        Set<String> keys = new TreeSet<>(jdbc.queryForList("""
                select c.conrelid::regclass::text || '.' || a.attname || ' ' || c.confdeltype::text
                  from pg_constraint c join pg_attribute a on a.attrelid = c.conrelid and a.attnum = any (c.conkey)
                 where c.contype = 'f' and c.confrelid in ('document'::regclass, 'obligation'::regclass)""", String.class));
        assertEquals(KNOWN_KEYS, keys, "a new foreign key: count it in DocumentDependencies, then add it here");
    }

    @Test
    void dependenciesSayWhatDeleteRemovesUnlinksAndKeeps() throws Exception {
        jdbc.update("""
                insert into document (regulator_id, code, doc_type, title, short_title, issued_on)
                select id, c, 'Circular', t, null, current_date from regulator, (values ('dep-main', 'Main circular'),
                       ('dep-old', 'Old circular'), ('dep-later', 'Later circular')) v(c, t) where regulator.code = 'RBI'""");
        jdbc.update("update document set ended_by_id = (select id from document where code = 'dep-main') where code = 'dep-old'");
        jdbc.update("""
                insert into document_link (from_doc_id, to_doc_id, relation)
                values ((select id from document where code = 'dep-main'), (select id from document where code = 'dep-old'), 'Replaces'),
                       ((select id from document where code = 'dep-later'), (select id from document where code = 'dep-main'), 'Changes')""");
        jdbc.update("insert into obligation (code, document_id, title) select 'dep-main-1', id, 'Keep records' from document where code = 'dep-main'");
        jdbc.update("insert into error_report (obligation_code, message) values ('dep-main-1', 'This duty is not in the text.')");
        jdbc.update("""
                insert into penalty (code, regulator_id, order_date, entity_name, document_id)
                select 'dep-penalty', r.id, current_date, 'A bank', d.id from regulator r, document d where r.code = 'RBI' and d.code = 'dep-main'""");
        jdbc.update("insert into activity_count (day, document_code, action, clicks, people) values (current_date, 'dep-main', 'OPEN_DOCUMENT', 7, 3)");

        JsonNode d = read(asEditor("/api/admin/documents/dep-main/dependencies"));
        assertEquals("Main circular", d.get("title").asText());
        assertTrue(d.get("endedBy").isNull());
        assertEquals("dep-old", d.at("/ends/0/code").asText());
        assertEquals("out", d.at("/links/0/direction").asText());
        assertEquals("dep-old", d.at("/links/0/code").asText());
        assertEquals("Replaces", d.at("/links/0/relation").asText());
        assertEquals("in", d.at("/links/1/direction").asText());
        assertEquals("dep-later", d.at("/links/1/code").asText());
        assertEquals("Circular", d.at("/links/1/type").asText());
        assertEquals(List.of("duties 1", "reports 1", "changes 0", "documentLinks 2"),
                List.of(count(d, "removedWithIt", "duties"), count(d, "removedWithIt", "reports"), count(d, "removedWithIt", "changes"),
                        count(d, "removedWithIt", "documentLinks")));
        assertEquals("reader reports", label(d, "removedWithIt", "reports"));
        assertEquals(List.of("penalties", "endedDocuments"), keys(d, "unlinked"));
        assertEquals(List.of("clicks"), keys(d, "keptCounts"));
        assertEquals("clicks 7", count(d, "keptCounts", "clicks"));
        for (String list : List.of("removedWithIt", "unlinked", "keptCounts"))
            d.get(list).forEach(c -> assertTrue(c.get("count").asLong() > 0, "only counts above zero"));

        JsonNode old = read(asEditor("/api/admin/documents/dep-old/dependencies"));
        assertEquals("dep-main", old.at("/endedBy/code").asText());
        assertEquals("Main circular", old.at("/endedBy/title").asText());

        mvc.perform(delete("/api/admin/documents/dep-main").with(user("editor")).with(csrf())).andExpect(status().isOk());
        assertEquals(0, jdbc.queryForObject("select count(*) from error_report where obligation_code = 'dep-main-1'", Long.class));
        assertNull(jdbc.queryForObject("select ended_by_id from document where code = 'dep-old'", Long.class));
        assertNull(jdbc.queryForObject("select document_id from penalty where code = 'dep-penalty'", Long.class));
        assertEquals(7, jdbc.queryForObject("select sum(clicks) from activity_count where document_code = 'dep-main'", Long.class));
        mvc.perform(asEditor("/api/admin/documents/dep-main/dependencies")).andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/documents/dep-old/dependencies")).andExpect(status().isUnauthorized());
    }

    private static List<String> keys(JsonNode d, String list) {
        List<String> out = new ArrayList<>();
        d.get(list).forEach(c -> out.add(c.get("key").asText()));
        return out;
    }

    private static String count(JsonNode d, String list, String key) {
        for (JsonNode c : d.get(list)) if (c.get("key").asText().equals(key)) return key + " " + c.get("count").asLong();
        return key + " 0";
    }

    private static String label(JsonNode d, String list, String key) {
        for (JsonNode c : d.get(list)) if (c.get("key").asText().equals(key)) return c.get("label").asText();
        return null;
    }

    // ---------- 5. How it works ----------

    @Test
    void howItWorksListsTheFlowTheParsersAndTheLimits() throws Exception {
        JsonNode h = read(asEditor("/api/admin/how-it-works"));
        List<String> steps = new ArrayList<>();
        h.get("steps").forEach(s -> steps.add(s.get("id").asText()));
        assertEquals(List.of("rss-ingest", "rbi-import", "reread-rbi-text", "apply-amendments", "ai-simplify", "trust-check", "re-anchor-quotes", "backfill-duty-dates",
                "scan-duty-sentences", "read-defined-terms", "sorting", "crosswalk", "return-links",
                "faq-links", "ai-duty-pass", "ai-check-duties", "golden-score", "editor-review", "publishing", "weekly-email", "readers",
                "delete-report-contacts"), steps);
        List<String> kinds = new ArrayList<>();
        h.get("steps").forEach(s -> kinds.add(s.get("kind").asText()));
        assertEquals(List.of("job", "job", "job", "job", "job", "timer", "job", "job", "job", "job", "timer", "timer", "timer", "timer", "job", "job", "job", "person",
                "person", "timer", "readers", "job"), kinds);
        JsonNode rbi = h.at("/steps/1");
        assertEquals("rbi-import", rbi.get("jobId").asText());
        assertFalse(rbi.get("scheduled").asBoolean(), "turned off in this test");
        assertTrue(rbi.get("nextRunAt").isNull());
        assertTrue(rbi.get("inputs").size() > 0);
        JsonNode trust = h.at("/steps/5");
        assertEquals("0 0 5 * * *", trust.get("cron").asText());
        assertEquals("Every day at 05:00 IST, and at start-up.", trust.get("when").asText());
        assertTrue(trust.get("jobId").isNull());
        assertTrue(trust.at("/lastRun/finishedAt").isTextual(), "it ran at start-up");
        JsonNode email = h.at("/steps/19");
        assertEquals("Turned off on this server.", email.get("when").asText(), "DIGEST_ENABLED is not set in this test");
        assertFalse(email.get("scheduled").asBoolean());
        assertFalse(email.get("available").asBoolean());
        assertThat(email.get("unavailableReason").asText(), startsWith("Not set up: "));

        List<String> parsers = new ArrayList<>();
        h.get("parsers").forEach(p -> parsers.add(p.get("id").asText()));
        assertEquals(List.of("rbi-page-parser", "rbi-text-facts", "entity-class-aliases", "withdrawn-list-parser", "faq-index-parser",
                "faq-page-parser", "chapter-reading",
                "obligation-matcher", "ai-run-record", "shadow-run", "rejection-memory", "clause-address", "quote-verifier", "sentence-picker", "fact-check", "meaning-words",
                "ai-checker", "due-rule-parser", "bearer-rules", "in-force-dates", "duty-sentence-scanner", "paragraph-versions", "duty-classifier",
                "amendment-grammar", "amendment-applier", "text-change-follow-up", "successor-rules", "repeal-annex-parser", "clause-spans", "annex-pdfs", "defined-terms", "carve-outs",
                "return-mentions", "faq-linker", "json-rule-engine", "document-matcher", "profile-parser", "export-gate", "golden-scorer",
                "review-order", "second-checks", "audit-sampling", "batch-accept", "report-contacts"), parsers, "in the flow's order");
        h.get("parsers").forEach(p -> {
            assertTrue(p.get("rules").size() > 0);
            assertTrue(p.get("limits").size() > 0);
        });
        assertTrue(h.get("limits").size() > 0);
        mvc.perform(get("/api/admin/how-it-works")).andExpect(status().isUnauthorized());
    }
}
