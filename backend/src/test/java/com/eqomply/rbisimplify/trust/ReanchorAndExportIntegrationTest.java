package com.eqomply.rbisimplify.trust;

import com.eqomply.rbisimplify.export.IcsReader;
import com.eqomply.rbisimplify.jobs.JobResult;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import com.eqomply.rbisimplify.jobs.JobRunner;
import com.eqomply.rbisimplify.jobs.ReanchorQuotesJob;
import com.eqomply.rbisimplify.obligation.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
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

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 1 on a fresh install (every migration, the seed pack, the morning trust check): a Direction that numbers its
 * paragraphs again in each chapter, with AI duties stored the old way (citing "2", quoting the whole paragraph). Their
 * quotes are hidden and counted by the trust gate until the re-anchor job places each on its exact sentence in the
 * right chapter, keeping codes, titles and review marks; a second run changes nothing. Then the exports: AI drafts
 * never leave, and a high-risk duty reaches the calendar only once an editor has checked it.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only",
        "app.public-base-url=https://rbi.example.com"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ReanchorAndExportIntegrationTest {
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

    @Autowired JdbcTemplate jdbc;
    @Autowired TrustBackfill backfill;
    @Autowired TrustGate gate;
    @Autowired QuoteReanchor reanchor;
    @Autowired JobRunner jobs;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    static final String CH1_2 = "These Directions shall apply to every NBFC in the Middle Layer.";
    static final String CH4_2 = "An NBFC shall submit the return on frauds to the Reserve Bank by March 31, 2027. "
            + "The return shall be signed by the Chief Compliance Officer.";
    static final String CH4_3 = "An NBFC shall review its fair practices code by March 31, 2027.";
    static final String CH4_4 = "An NBFC shall maintain a register of complaints.";
    static final String NO_TEXT_QUOTE = "Banks shall report frauds to the Reserve Bank within 14 days. Provided that frauds below "
            + "Rs. 1 lakh may be reported in the quarterly return.";

    /** The return (high risk), passes every check once placed. */
    static final String RETURN = "ai-md-rep-1";
    /** A policy duty, passes every check once placed. */
    static final String POLICY = "ai-md-rep-2";
    /** Turns "shall" into "may" and names a date RBI's text doesn't: stays an AI draft. */
    static final String DRAFT = "ai-md-rep-3";
    /** A return an editor has checked. */
    static final String REVIEWED_RETURN = "ai-md-rep-5";
    /** A quote whose words RBI never wrote: the morning check removes it. */
    static final String MADE_UP = "ai-md-rep-4";
    /** A document whose paragraph text isn't stored. */
    static final String NO_TEXT = "ai-nt-none-1";

    @BeforeEach
    void loadOnce() {
        if (jdbc.queryForObject("select count(*) from document where code = 'md-rep'", Integer.class) > 0) return;
        for (String code : List.of("md-rep", "nt-none")) {
            jdbc.update("""
                    insert into document (regulator_id, code, doc_type, title, short_title, issued_on, effective_text, status, applicability,
                                          applicability_from, published, effective_on)
                    select regulator_id, ?, doc_type, ?, ?, issued_on, effective_text, status, applicability, applicability_from, true, effective_on
                      from document where code = 'kyc'""", code, "Directions " + code, "Directions " + code);
        }
        long doc = id("document", "md-rep");
        long c1 = chapter(doc, "c1", "Chapter I: Preliminary", 1), c4 = chapter(doc, "c4", "Chapter IV: Fair Practices", 4);
        paragraph(c1, doc, "1", "These Directions shall come into force at once.", 1);
        paragraph(c1, doc, "2", CH1_2, 2);
        paragraph(c4, doc, "2", CH4_2, 3);
        paragraph(c4, doc, "3", CH4_3, 4);
        paragraph(c4, doc, "4", CH4_4, 5);
        // Stored the old way: a bare "2" for Chapter IV's paragraph 2 and the whole paragraph as the quote.
        duty(doc, RETURN, "2", "File the fraud return by March 31, 2027", "Submit the fraud return to RBI by March 31, 2027.", CH4_2,
                "by March 31, 2027", "return", true);
        duty(doc, POLICY, "3", "Review the fair practices code by March 31, 2027", "The NBFC must review its code by March 31, 2027.", CH4_3,
                "by March 31, 2027", "policy", true);
        duty(doc, DRAFT, "4", "Keep a complaints register", "NBFCs may keep a register of complaints.", CH4_4, "by February 1, 2027",
                "process", true);
        duty(doc, MADE_UP, "2", "Apply to NBFCs", "Plain.", "Words RBI never wrote.", null, "process", false);
        duty(doc, REVIEWED_RETURN, "IV/2", "Get the fraud return signed by the CCO", "The Chief Compliance Officer must sign the return.",
                CH4_2, "by March 31, 2027", "return", true);
        jdbc.update("update obligation set review_state = 'reviewed', reviewed_by = 'editor1', reviewed_at = now() where code = ?", REVIEWED_RETURN);
        duty(id("document", "nt-none"), NO_TEXT, "8", "Report frauds within 14 days", "Banks must report frauds within 14 days.",
                NO_TEXT_QUOTE, "within 14 days", "process", false);
        backfill.runNow();
    }

    @Test
    @Order(1)
    void oldQuotesAreHiddenUntilTheReanchorJobPlacesThemThenItChangesNothing() throws Exception {
        assertTrue(bool("awaiting_reanchor", RETURN), "an old quote in a document that repeats numbers waits");
        assertNull(str("quote", MADE_UP), "a quote whose words aren't in RBI's text is removed by the morning check");
        TrustGate.Metrics before = gate.metrics();
        assertTrue(before.hiddenQuotesAwaitingReanchor() >= 4, before.toString());
        assertTrue(GateState.of(before).reasons().stream().anyMatch(r -> r.contains("hidden until the re-anchor job")), GateState.of(before).reasons().toString());
        mvc.perform(get("/api/documents/md-rep")).andExpect(status().isOk())
                .andExpect(jsonPath("$.obligations[?(@.code == '" + RETURN + "')]").isNotEmpty())
                .andExpect(jsonPath("$.obligations[?(@.code == '" + RETURN + "' && @.quote)]").isEmpty());
        mvc.perform(get("/api/admin/jobs").with(user("editor1"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.jobs[?(@.id == 're-anchor-quotes')].scheduled").value(false));
        Map<String, Object> rowBefore = row(RETURN);

        JobResult first = jobs.runAndWait(ReanchorQuotesJob.ID, Trigger.MANUAL, "editor1");
        assertEquals(JobResult.Outcome.SUCCEEDED, first.outcome(), first.summary());
        assertTrue(((Number) first.details().get("anchored")).intValue() >= 4, first.summary());
        assertTrue(((Number) first.details().get("noSource")).intValue() >= 1, first.summary());

        // Placed on its exact sentence in Chapter IV, and nothing else of it changed.
        Map<String, Object> placed = row(RETURN);
        assertEquals("An NBFC shall submit the return on frauds to the Reserve Bank by March 31, 2027.", placed.get("quote"));
        assertEquals(0, placed.get("quote_start"));
        assertEquals("IV/2", placed.get("quote_para"));
        assertEquals("Ch IV, 2", placed.get("address"));
        assertEquals(QuoteSpan.sha(CH4_2), placed.get("quote_source_sha"));
        assertEquals("paragraph", placed.get("quote_anchor"));
        assertEquals(false, placed.get("awaiting_reanchor"));
        assertEquals(true, placed.get("quote_verified"));
        for (String kept : List.of("code", "title", "para", "review_state", "plain", "due_on")) assertEquals(rowBefore.get(kept), placed.get(kept), kept);
        assertEquals(List.of(true, true, true, true), List.of(placed.get("check_sentence_found"), placed.get("check_facts_match"),
                placed.get("check_meaning_kept"), placed.get("check_due_read")));
        assertEquals("The return shall be signed by the Chief Compliance Officer.", str("quote", REVIEWED_RETURN));
        assertEquals("reviewed", str("review_state", REVIEWED_RETURN), "a review mark is kept");
        assertEquals(false, row(DRAFT).get("check_meaning_kept"));

        // No paragraph text: placed inside its own stored quote, and it can't be checked against RBI's text.
        Map<String, Object> noText = row(NO_TEXT);
        assertEquals(NO_TEXT_QUOTE, noText.get("quote"), "the stored quote is kept whole");
        assertEquals("stored_quote", noText.get("quote_anchor"));
        assertEquals("Para 8", noText.get("address"));
        assertNull(noText.get("check_sentence_found"));
        assertEquals(false, noText.get("quote_verified"));

        TrustGate.Metrics after = gate.metrics();
        assertEquals(0, after.hiddenQuotesAwaitingReanchor(), after.toString());
        assertEquals(1, after.ambiguousCitations(), "the duty whose quote was removed still cites a bare \"2\": it can't be placed");
        assertTrue(bool("citation_ambiguous", MADE_UP));
        assertEquals(List.of("1 AI duty cites a paragraph number used in more than one chapter."),
                GateState.of(after).reasons().stream().filter(r -> r.contains("re-anchor") || r.contains("more than one chapter")).toList());
        Map<String, JsonNode> shown = new HashMap<>();
        json.readTree(mvc.perform(get("/api/documents/md-rep")).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8)).get("obligations").forEach(o -> shown.put(o.get("code").asText(), o));
        JsonNode ret = shown.get(RETURN);
        assertEquals("An NBFC shall submit the return on frauds to the Reserve Bank by March 31, 2027.", ret.path("quote").asText());
        assertEquals("AUTO_CHECKED", ret.at("/sourceTag/kind").asText());
        assertEquals("Ch IV, 2", ret.path("address").asText());
        assertTrue(ret.at("/checks/sentenceFound").asBoolean());
        assertEquals("AI_UNCHECKED", shown.get(DRAFT).at("/sourceTag/kind").asText());
        assertTrue(shown.get(DRAFT).at("/checks/problems").toString().contains("Meaning flipped: shall became may"));
        assertEquals("Ch IV, 2", shown.get(REVIEWED_RETURN).at("/sourceTag/address").asText());
        mvc.perform(get("/api/admin/review/items/" + RETURN).with(user("editor1"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.quotePara").value("IV/2"))
                .andExpect(jsonPath("$.quoteStart").value(0))
                .andExpect(jsonPath("$.paragraphs[0].address").value("IV/2"))
                .andExpect(jsonPath("$.checks.factsMatch").value(true))
                .andExpect(jsonPath("$.sourceTag.kind").value("AUTO_CHECKED"));
        mvc.perform(get("/api/admin/review/items/" + REVIEWED_RETURN).with(user("editor1"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceTag.kind").value("REVIEWED"))
                .andExpect(jsonPath("$.sourceTag.address").value("Ch IV, 2"));

        QuoteReanchor.Report second = reanchor.run();
        assertEquals(0, second.anchored(), second.toString());
        assertEquals(0, second.noSource(), second.toString());
        assertTrue(second.unchanged() >= 5, second.toString());
        Map<String, Object> again = row(RETURN);
        for (String k : List.of("quote", "quote_start", "quote_end", "quote_para", "quote_source_sha", "address")) assertEquals(placed.get(k), again.get(k), k);

        // The morning check keeps what the job placed.
        backfill.runNow();
        assertEquals(true, row(RETURN).get("quote_verified"));
        assertEquals(false, row(RETURN).get("awaiting_reanchor"));
    }

    @Test
    @Order(2)
    void aiDraftsNeverLeaveAndHighRiskLinesReachTheCalendarOnlyOnceAnEditorCheckedThem() throws Exception {
        reanchor.run();
        String csv = mvc.perform(get("/api/export/register.csv").param("scope", "all")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String firstLine = csv.substring(1, csv.indexOf("\r\n"));
        assertTrue(firstLine.matches("\"?[\\d,]+ lines? left out: AI drafts that no automatic check has passed\\.\"?"), firstLine);
        assertTrue(csv.contains(RETURN + ","), "a line that passed the automatic checks is exported");
        assertTrue(csv.contains("Passed automatic checks · not read by a person"));
        assertTrue(csv.contains(REVIEWED_RETURN + ","));
        assertTrue(csv.contains("Checked by an editor · "), csv.substring(0, 400));
        assertFalse(csv.contains(DRAFT + ","), "an AI draft is not exported");

        for (String include : List.of("false", "true")) {
            String ics = mvc.perform(get("/api/export/calendar.ics").param("scope", "all").param("includeUncheckedAi", include))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            Set<String> uids = new HashSet<>();
            IcsReader.read(ics).events().forEach(e -> uids.add(e.get("UID")));
            assertTrue(uids.contains(POLICY + "-due-20270331@rbi-simplify"), uids.toString());
            assertTrue(uids.contains(REVIEWED_RETURN + "-due-20270331@rbi-simplify"), "an editor checked this return");
            assertFalse(uids.contains(RETURN + "-due-20270331@rbi-simplify"), "a return that passed only the automatic checks waits for an editor");
            assertFalse(uids.contains(DRAFT + "-due-20270201@rbi-simplify"), "an AI draft never reaches the calendar, even when asked for");
            assertTrue(ics.contains("X-WR-CALDESC:"), "the calendar says what it left out");
        }
    }

    // ---- helpers ----------------------------------------------------------------------------------------------------

    private long id(String table, String code) {
        return jdbc.queryForObject("select id from " + table + " where code = ?", Long.class, code);
    }

    private long chapter(long doc, String code, String name, int order) {
        return jdbc.queryForObject("insert into chapter (document_id, code, name, sort_order) values (?, ?, ?, ?) returning id",
                Long.class, doc, code, name, order);
    }

    private void paragraph(long chapter, long doc, String no, String body, int order) {
        jdbc.update("insert into paragraph (chapter_id, document_id, no, body, sort_order) values (?, ?, ?, ?, ?)", chapter, doc, no, body, order);
    }

    private void duty(long doc, String code, String para, String title, String plain, String quote, String due, String type, boolean verified) {
        jdbc.update("""
                insert into obligation (code, document_id, para, title, plain, quote, steps, source, quote_verified, duty_type, classified_by, sort_order)
                values (?, ?, ?, ?, ?, ?, ?::jsonb, 'ai', ?, ?, 'ai', 1000)""",
                code, doc, para, title, plain, quote, due == null ? "[]" : "[\"Due: " + due + "\"]", verified, type);
    }

    private Map<String, Object> row(String code) {
        return jdbc.queryForMap("select * from obligation where code = ?", code);
    }

    private String str(String column, String code) {
        return jdbc.queryForObject("select " + column + " from obligation where code = ?", String.class, code);
    }

    private boolean bool(String column, String code) {
        return Boolean.TRUE.equals(jdbc.queryForObject("select " + column + " from obligation where code = ?", Boolean.class, code));
    }
}
