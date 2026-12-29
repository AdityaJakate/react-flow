package com.eqomply.rbisimplify.structure;

import com.eqomply.rbisimplify.accuracy.PublicAccuracy;
import com.eqomply.rbisimplify.ai.AiObligationSync;
import com.eqomply.rbisimplify.ai.AiResult;
import com.eqomply.rbisimplify.ai.AiSimplifyService;
import com.eqomply.rbisimplify.carveout.CarveOuts;
import com.eqomply.rbisimplify.definition.DefinedTerms;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.document.ParagraphVersions;
import com.eqomply.rbisimplify.document.ParagraphVersionsChanged;
import com.eqomply.rbisimplify.ingest.rbi.AnnexPdfFixture;
import com.eqomply.rbisimplify.ingest.rbi.RbiImportProperties;
import com.eqomply.rbisimplify.ingest.rbi.RbiImportService;
import com.eqomply.rbisimplify.ingest.rbi.RbiPageFetcher;
import com.eqomply.rbisimplify.ingest.rbi.RbiPageParser;
import com.eqomply.rbisimplify.jobs.JobResult;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import com.eqomply.rbisimplify.jobs.JobRunner;
import com.eqomply.rbisimplify.jobs.ReadDefinedTermsJob;
import com.eqomply.rbisimplify.jobs.ReanchorQuotesJob;
import com.eqomply.rbisimplify.obligation.ParagraphIndex;
import com.eqomply.rbisimplify.obligation.QuoteSpan;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * E1, E2, E5, E7 and E8 end to end: a duty citing a clause is addressed and placed in that clause; a quote placed before
 * clauses were read gains its clause from the re-anchor job; defined terms are read and linked, and a changed definition
 * sends a checked duty back with a review row; a carve-out changes who a duty covers only once an editor confirms it;
 * annex PDFs are read into the document (only from RBI's hosts, capped, failures kept and never fatal); the public
 * accuracy figures are cached and hold no per-person data. TEST DATA: every document, paragraph and annex here was
 * written for this test in RBI's style; none is quoted from a real RBI document.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only",
        "app.amendments.cron=-", "app.terms.cron=-", "app.rbi-import.delay-ms=0"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class Phase3StructureIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final String DOC = "md-st-fraud", ANNEX_DOC = "md-st-annex";
    static final String DEFINITIONS = "(1) In these Directions, unless the context otherwise requires:\n"
            + "(i) \"Board\" means the Board of Directors of the NBFC;\n"
            + "(ii) \"Principal Officer\" means the officer nominated to report to the FIU.";
    static final String FIVE = "(1) Every NBFC shall have a Board approved fraud policy.\n(2) The NBFC shall:\n"
            + "(a) report every fraud of ₹1 lakh or more to RBI within 14 days;\n(b) report frauds below ₹1 lakh every quarter.\n"
            + "This paragraph shall not apply to Base Layer NBFCs.";
    static final String SIX = "The Principal Officer shall file the fraud report with the FIU every month.";
    static final String CLAUSE_A = "report every fraud of ₹1 lakh or more to RBI within 14 days;";

    static final String PAGE_URL = "https://www.rbi.org.in/Scripts/BS_ViewMasDirections.aspx?id=99901";
    static final String A1 = "https://rbidocs.rbi.org.in/rdocs/content/pdfs/TESTA1.pdf";
    static final String A2 = "https://example.com/rdocs/TESTA2.pdf";
    static final String A3 = "https://rbidocs.rbi.org.in/rdocs/content/pdfs/TESTA3.pdf";
    static final String A4 = "https://rbidocs.rbi.org.in/rdocs/content/pdfs/TESTA4.pdf";
    static final String PAGE = "<html><body><main><h1>Master Directions</h1><div>"
            + "<a href=\"https://rbidocs.rbi.org.in/rdocs/notification/PDFs/TESTWHOLE.PDF\"><img alt=\"PDF\"></a>"
            + "<h2>Master Direction - Large Exposures (TEST DATA)</h2><table><tbody><tr><td>"
            + "<p>RBI/2026-27/999</p><p>November 3, 2026</p><p>All NBFCs</p><p>Madam / Dear Sir,</p>"
            + "<p>1. NBFCs shall report large exposures every quarter in the format in <a href=\"" + A1 + "\">Annex I</a>.</p>"
            + "<p>2. The checklist is in <a href=\"" + A2 + "\">Annex II</a> and the tables in <a href=\"" + A3 + "\">Annex III</a>"
            + " and <a href=\"" + A4 + "\">Annex IV</a>.</p>"
            + "<p>Yours faithfully,</p><p>(A. B. Kumar)<br>Chief General Manager</p></td></tr></tbody></table></div></main></body></html>";

    /** Serves the test page and annex PDFs without pausing; anything else fails as RBI's site would. */
    static class FixturePages extends RbiPageFetcher {
        final Map<String, String> pages = new ConcurrentHashMap<>();
        final List<String> files = Collections.synchronizedList(new ArrayList<>());

        FixturePages(RbiImportProperties props) { super(props); pages.put(PAGE_URL, PAGE); }

        @Override public String fetch(String url, Duration timeout) {
            String p = pages.get(url);
            if (p == null) throw new IllegalStateException("HTTP 500 from " + url);
            return p;
        }

        @Override public byte[] fetchFile(String url, long maxBytes) throws Exception {
            files.add(url);
            if (!allowedFile(url)) throw new IllegalArgumentException("Not one of RBI's hosts: " + url);
            if (url.equals(A1)) return AnnexPdfFixture.annex();
            if (url.equals(A3)) throw new TooLarge("The file is " + (maxBytes + 1) + " bytes, over the " + maxBytes + " byte limit.");
            throw new IllegalStateException("HTTP 500 from " + url);
        }

        @Override public void pause() {}
    }

    @TestConfiguration
    static class Fixtures {
        @Bean @Primary
        FixturePages fixturePages(RbiImportProperties props) { return new FixturePages(props); }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired TransactionTemplate tx;
    @Autowired DocumentRepository documents;
    @Autowired AiObligationSync sync;
    @Autowired DefinedTerms terms;
    @Autowired CarveOuts carveOuts;
    @Autowired JobRunner jobs;
    @Autowired ApplicationEventPublisher events;
    @Autowired PublicAccuracy accuracy;
    @Autowired RbiImportService importer;
    @Autowired FixturePages pages;

    static long docId;

    @BeforeEach
    void loadOnce() {
        if (jdbc.queryForObject("select count(*) from document where code = ?", Integer.class, DOC) > 0) return;
        docId = jdbc.queryForObject("""
                insert into document (regulator_id, code, doc_type, title, short_title, issued_on, effective_on, text_status, published, applicability)
                select id, ?, 'Master Direction', 'Master Direction - Frauds (TEST DATA)', 'Frauds (TEST DATA)', date '2024-01-01',
                       date '2024-01-01', 'Loaded', true, '{"attr": "entityType", "in": ["NBFC"]}'::jsonb
                  from regulator where code = 'RBI' returning id""", Long.class, DOC);
        long c1 = chapter(docId, "c1", "Chapter I - Preliminary", 1);
        long c2 = chapter(docId, "c2", "Chapter II - Reporting", 2);
        para(docId, c1, "3", DEFINITIONS, 1);
        para(docId, c2, "5", FIVE, 1);
        para(docId, c2, "6", SIX, 2);
        jdbc.update("update document set summary = '[]'::jsonb where id = ?", docId);
    }

    private long chapter(long doc, String code, String name, int sort) {
        return jdbc.queryForObject("insert into chapter (document_id, code, name, sort_order) values (?, ?, ?, ?) returning id", Long.class,
                doc, code, name, sort);
    }

    private void para(long doc, long chapter, String no, String body, int sort) {
        jdbc.update("insert into paragraph (chapter_id, document_id, no, body, sort_order) values (?, ?, ?, ?, ?)", chapter, doc, no, body, sort);
    }

    private JsonNode read(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private ResultActions asEditor(MockHttpServletRequestBuilder b) throws Exception {
        return mvc.perform(b.with(user("editor1").roles("ADMIN")).with(csrf()));
    }

    private String code(String title) {
        return jdbc.queryForObject("select code from obligation where document_id = ? and title = ? and retired_at is null", String.class, docId, title);
    }

    private JsonNode item(String code) throws Exception {
        return read(asEditor(get("/api/admin/review/items/" + code)).andExpect(status().isOk()));
    }

    private JsonNode register(String profile) throws Exception {
        return read(mvc.perform(get("/api/view").param("profile", profile)).andExpect(status().isOk()));
    }

    private static JsonNode obligation(JsonNode view, String code) {
        for (JsonNode o : view.get("obligations")) if (code.equals(o.get("code").asText())) return o;
        return null;
    }

    static final String CLAUSE_TITLE = "Report frauds below ₹1 lakh every quarter", POLICY_TITLE = "Have a Board approved fraud policy",
            FIU_TITLE = "File the fraud report with the FIU every month";

    // ---------- E1 clause addresses ----------

    @Test
    @Order(1)
    void aCitationOfAClauseIsPlacedInThatClauseAndAddressedByIt() throws Exception {
        AiResult r = new AiResult(List.of(), "", List.of(
                new AiResult.Duty(CLAUSE_TITLE, "Report smaller frauds each quarter.", List.of("5(2)(b)"), "every quarter", "return", List.of()),
                new AiResult.Duty(POLICY_TITLE, "The Board must approve a fraud policy.", List.of("5"), "", "policy", List.of(),
                        "Every NBFC shall have a Board approved fraud policy."),
                new AiResult.Duty(FIU_TITLE, "The Principal Officer files it monthly.", List.of("6"), "every month", "return", List.of()),
                new AiResult.Duty("Report big frauds to RBI within 14 days", "Report.", List.of("5(9)"), "within 14 days", "return", List.of())),
                List.of());
        tx.executeWithoutResult(s -> {
            Document d = documents.findByCode(DOC).orElseThrow();
            AiSimplifyService.Built b = AiSimplifyService.dutiesFrom(d, r);
            sync.sync(d, b.duties(), ParagraphIndex.of(d));
        });
        Map<String, Object> clause = jdbc.queryForMap("select address, clause_label, clause_start, clause_end, quote, quote_start, quote_para "
                + "from obligation where code = ?", code(CLAUSE_TITLE));
        assertEquals("Para 5(2)(b)", clause.get("address"));
        assertEquals("(2)(b)", clause.get("clause_label"));
        assertEquals("(b) report frauds below ₹1 lakh every quarter.",
                FIVE.substring((Integer) clause.get("clause_start"), (Integer) clause.get("clause_end")));
        assertEquals("5", clause.get("quote_para"), "the quote's paragraph is the paragraph: its offsets stay paragraph offsets");
        assertTrue(((String) clause.get("quote")).contains("report frauds below ₹1 lakh every quarter"), (String) clause.get("quote"));
        assertEquals("Para 5(1)", jdbc.queryForObject("select address from obligation where code = ?", String.class, code(POLICY_TITLE)));
        assertEquals("Para 6", jdbc.queryForObject("select address from obligation where code = ?", String.class, code(FIU_TITLE)));
        assertEquals("Para 5(2)(a)", jdbc.queryForObject("select address from obligation where code = ?", String.class, code("Report big frauds to RBI within 14 days")),
                "(9) isn't in paragraph 5: the address names where the quote is, never the guessed clause");

        JsonNode it = item(code(CLAUSE_TITLE));
        assertEquals("Para 5(2)(b)", it.get("address").asText());
        assertEquals("(2)(b)", it.at("/clause/label").asText());
        assertEquals((Integer) clause.get("clause_start"), it.at("/clause/start").asInt());
        JsonNode detail = read(mvc.perform(get("/api/documents/" + DOC)).andExpect(status().isOk()));
        Set<String> addresses = new HashSet<>();
        detail.get("obligations").forEach(o -> addresses.add(o.get("address").asText()));
        assertTrue(addresses.containsAll(Set.of("Para 5(2)(b)", "Para 5(1)", "Para 6")), addresses.toString());
    }

    @Test
    @Order(2)
    void theReanchorJobGivesAnOlderPlacedQuoteItsClause() {
        // A duty placed before clauses were read: its quote sits in 5(2)(a), its address names only the paragraph.
        QuoteSpan span = QuoteSpan.find(FIVE, CLAUSE_A);
        jdbc.update("""
                insert into obligation (code, document_id, para, title, quote, source, review_state, quote_verified, quote_start, quote_end,
                                        quote_para, quote_source_sha, quote_anchor, address, due_kind, sort_order,
                                        check_sentence_found, check_facts_match, check_meaning_kept, check_due_read)
                values ('ai-st-old', ?, '5', 'Report frauds of ₹1 lakh or more within 14 days', ?, 'ai', 'unchecked', true, ?, ?, '5', ?,
                        'paragraph', 'Para 5', 'undated', 900, true, true, true, true)""",
                docId, CLAUSE_A, span.start(), span.end(), QuoteSpan.sha(FIVE));
        JobResult r = jobs.runAndWait(ReanchorQuotesJob.ID, Trigger.MANUAL, "editor1");
        assertEquals(JobResult.Outcome.SUCCEEDED, r.outcome(), r.toString());
        Map<String, Object> o = jdbc.queryForMap("select address, clause_label, quote_start from obligation where code = 'ai-st-old'");
        assertEquals("Para 5(2)(a)", o.get("address"));
        assertEquals("(2)(a)", o.get("clause_label"));
        assertEquals(FIVE.indexOf(CLAUSE_A), o.get("quote_start"), "the quote itself didn't move");
    }

    // ---------- E5 defined terms ----------

    @Test
    @Order(3)
    void definitionsAreReadAndDutiesLinkedToTheTermsTheyUse() throws Exception {
        JobResult r = jobs.runAndWait(ReadDefinedTermsJob.ID, Trigger.MANUAL, "editor1", Map.of("documents", DOC));
        assertEquals(JobResult.Outcome.SUCCEEDED, r.outcome(), r.toString());
        assertEquals(2, ((Number) r.details().get("terms")).intValue());
        JsonNode list = read(mvc.perform(get("/api/documents/" + DOC + "/terms")).andExpect(status().isOk()));
        assertEquals(2, list.size());
        assertEquals("Board", list.get(0).get("term").asText());
        assertEquals("Para 3(1)(i)", list.get(0).get("address").asText());
        assertEquals("(i) \"Board\" means the Board of Directors of the NBFC;", list.get(0).get("text").asText());
        assertEquals("Principal Officer", list.get(1).get("term").asText());
        mvc.perform(get("/api/documents/md-no-such/terms")).andExpect(status().isNotFound());

        assertEquals(List.of("Board"), jdbc.queryForList("""
                select t.term from obligation_term ot join defined_term t on t.id = ot.defined_term_id where ot.obligation_code = ?""",
                String.class, code(POLICY_TITLE)));
        JsonNode fiu = item(code(FIU_TITLE));
        assertEquals("Principal Officer", fiu.at("/terms/0/term").asText());
        assertEquals("Para 3(1)(ii)", fiu.at("/terms/0/address").asText());
        assertEquals(0, item(code(CLAUSE_TITLE)).get("terms").size(), "a duty that uses no term lists none");
        JsonNode detail = read(mvc.perform(get("/api/documents/" + DOC)).andExpect(status().isOk()));
        boolean shown = false;
        for (JsonNode o : detail.get("obligations")) if (o.get("code").asText().equals(code(POLICY_TITLE))) shown = o.at("/terms/0/term").asText().equals("Board");
        assertTrue(shown, "the reader's duty card has the terms too");
    }

    @Test
    @Order(4)
    void aChangedDefinitionSendsCheckedDutiesBackWithAReviewRow() throws Exception {
        String fiuCode = code(FIU_TITLE), policyCode = code(POLICY_TITLE);
        jdbc.update("update obligation set review_state = 'reviewed', reviewed_by = 'asha', reviewed_at = now() where code in (?, ?)", fiuCode, policyCode);
        int rowsBefore = jdbc.queryForObject("select count(*) from obligation_review where obligation_code = ?", Integer.class, policyCode);
        // An amendment rewrites the Principal Officer's definition (spacing-only changes to Board's are no change).
        String amended = DEFINITIONS.replace("the officer nominated to report to the FIU", "the officer of the rank of General Manager nominated by the Board")
                .replace("Board of Directors", "Board  of Directors");
        jdbc.update("update paragraph set body = ? where document_id = ? and no = '3'", amended, docId);
        events.publishEvent(new ParagraphVersionsChanged(docId, DOC, "amendment:nt-st-1",
                List.of(new ParagraphVersionsChanged.Change("c1/3", "3", ParagraphVersionsChanged.Change.CHANGED, LocalDate.of(2026, 12, 1)))));

        Map<String, Object> o = jdbc.queryForMap("select review_state, reopened_reason from obligation where code = ?", fiuCode);
        assertEquals("unchecked", o.get("review_state"));
        assertEquals("definition_changed", o.get("reopened_reason"));
        Map<String, Object> row = jdbc.queryForMap("""
                select verdict, reason_code, actor, note from obligation_review where obligation_code = ? order by id desc limit 1""", fiuCode);
        assertEquals("reopen", row.get("verdict"));
        assertEquals("definition_changed", row.get("reason_code"));
        assertEquals("amendment:nt-st-1", row.get("actor"));
        assertTrue(((String) row.get("note")).contains("\"Principal Officer\" (Para 3(1)(ii)) changed"), (String) row.get("note"));
        assertEquals("reviewed", jdbc.queryForObject("select review_state from obligation where code = ?", String.class, policyCode),
                "a definition whose words didn't change sends nobody back");
        assertEquals(rowsBefore, jdbc.queryForObject("select count(*) from obligation_review where obligation_code = ?", Integer.class, policyCode));
        JsonNode history = read(asEditor(get("/api/admin/obligations/" + fiuCode + "/history")).andExpect(status().isOk()));
        assertTrue(history.toString().contains("A definition it uses changed"), history.toString());
        assertEquals("definition_changed", item(fiuCode).get("reopenedReason").asText());
        assertTrue(jdbc.queryForObject("select body from defined_term where term = 'Principal Officer'", String.class).contains("General Manager"));

        // Read again with nothing changed: nobody else goes back.
        jdbc.update("update obligation set review_state = 'reviewed', reviewed_by = 'asha', reviewed_at = now() where code = ?", fiuCode);
        terms.refresh(docId, "import");
        assertEquals("reviewed", jdbc.queryForObject("select review_state from obligation where code = ?", String.class, fiuCode));
    }

    // ---------- E7 carve-outs ----------

    @Test
    @Order(5)
    void aCarveOutChangesWhoTheDutyCoversOnlyOnceAnEditorConfirmsIt() throws Exception {
        CarveOuts.Report r = carveOuts.scan(docId);
        assertEquals(1, r.sentences());
        String clauseCode = code(CLAUSE_TITLE), policyCode = code(POLICY_TITLE), fiuCode = code(FIU_TITLE);
        assertEquals(Set.of(clauseCode, policyCode, code("Report big frauds to RBI within 14 days"), "ai-st-old"),
                new HashSet<>(jdbc.queryForList("select obligation_code from obligation_carve_out where document_id = ?", String.class, docId)),
                "every duty of paragraph 5, none of paragraph 6");
        String base = "{\"entityType\":\"NBFC\",\"layer\":\"Base Layer\"}", middle = "{\"entityType\":\"NBFC\",\"layer\":\"Middle Layer\"}";

        JsonNode before = obligation(register(base), clauseCode);
        assertNotNull(before, "until an editor confirms, the duty still covers Base Layer NBFCs");
        assertFalse(before.at("/carveOut/confirmed").asBoolean());
        assertEquals("Para 5", before.at("/carveOut/address").asText());
        assertEquals("Base Layer NBFCs", before.at("/carveOut/entityTypes/0").asText());
        assertEquals("excludes", before.at("/carveOut/kind").asText());
        assertEquals("Who it covers may be narrower: see para 5", before.at("/carveOut/line").asText());
        assertEquals("inherited", item(clauseCode).get("applicabilityFrom").asText());
        assertFalse(item(clauseCode).at("/carveOut/confirmed").asBoolean());

        mvc.perform(post("/api/admin/obligations/" + clauseCode + "/carve-out").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"confirm\"}")).andExpect(status().isUnauthorized());
        JsonNode confirmed = read(asEditor(post("/api/admin/obligations/" + clauseCode + "/carve-out").contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"confirm\"}")).andExpect(status().isOk()));
        assertTrue(confirmed.at("/carveOut/confirmed").asBoolean());
        assertEquals("carve_out", confirmed.get("applicabilityFrom").asText());
        assertEquals("Doesn't cover Base Layer NBFCs, as para 5 says", confirmed.at("/carveOut/line").asText());
        Map<String, Object> row = jdbc.queryForMap("select verdict, actor, changes::text changes from obligation_review where obligation_code = ? "
                + "order by id desc limit 1", clauseCode);
        assertEquals("carve_out_confirm", row.get("verdict"));
        assertEquals("editor1", row.get("actor"));
        assertTrue(((String) row.get("changes")).contains("applicability"));

        assertNull(obligation(register(base), clauseCode), "now it doesn't cover Base Layer NBFCs");
        assertNotNull(obligation(register(base), policyCode), "the unconfirmed duty of the same paragraph still does");
        assertNotNull(obligation(register(middle), clauseCode), "and it still covers Middle Layer NBFCs");

        asEditor(post("/api/admin/obligations/" + clauseCode + "/carve-out").contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"confirm\"}")).andExpect(status().isConflict());
        asEditor(post("/api/admin/obligations/" + policyCode + "/carve-out").contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"reject\"}")).andExpect(status().isBadRequest());
        asEditor(post("/api/admin/obligations/" + policyCode + "/carve-out").contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"maybe\"}")).andExpect(status().isBadRequest());
        asEditor(post("/api/admin/obligations/" + fiuCode + "/carve-out").contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"confirm\"}")).andExpect(status().isNotFound());
        asEditor(post("/api/admin/obligations/no-such/carve-out").contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"confirm\"}")).andExpect(status().isNotFound());
        asEditor(post("/api/admin/obligations/" + policyCode + "/verdict").contentType(MediaType.APPLICATION_JSON)
                .content("{\"verdict\":\"carve_out_confirm\"}")).andExpect(status().isBadRequest());

        String ruleBefore = jdbc.queryForObject("select applicability::text from obligation where code = ?", String.class, policyCode);
        JsonNode rejected = read(asEditor(post("/api/admin/obligations/" + policyCode + "/carve-out").contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"reject\",\"note\":\"The policy duty is the Board's, for every layer.\"}")).andExpect(status().isOk()));
        assertTrue(rejected.get("carveOut") == null || rejected.get("carveOut").isNull(), "a turned-down carve-out isn't shown");
        assertEquals(ruleBefore, jdbc.queryForObject("select applicability::text from obligation where code = ?", String.class, policyCode));
        assertEquals("carve_out_reject", jdbc.queryForObject("select verdict from obligation_review where obligation_code = ? order by id desc limit 1",
                String.class, policyCode));
        assertNotNull(obligation(register(base), policyCode));

        // Scanning again keeps the editors' decisions.
        carveOuts.scan(docId);
        assertEquals(Map.of(clauseCode, "confirmed", policyCode, "rejected"), Map.of(
                clauseCode, jdbc.queryForObject("select state from obligation_carve_out where obligation_code = ?", String.class, clauseCode),
                policyCode, jdbc.queryForObject("select state from obligation_carve_out where obligation_code = ?", String.class, policyCode)));
    }

    @Test
    @Order(6)
    void whenTheSentenceGoesAConfirmedCarveOutStopsNarrowing() throws Exception {
        String clauseCode = code(CLAUSE_TITLE);
        // A duty with an editor's own rule: confirming adds the carve-out to it, and losing the carve-out gives it back.
        String bigCode = code("Report big frauds to RBI within 14 days");
        String editorRule = "{\"attr\": \"layer\", \"in\": [\"Base Layer\", \"Middle Layer\"]}";
        jdbc.update("update obligation set applicability = ?::jsonb, applicability_from = 'editor' where code = ?", editorRule, bigCode);
        asEditor(post("/api/admin/obligations/" + bigCode + "/carve-out").contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"confirm\"}")).andExpect(status().isOk());
        assertEquals("carve_out", jdbc.queryForObject("select applicability_from from obligation where code = ?", String.class, bigCode));
        jdbc.update("update paragraph set body = ? where document_id = ? and no = '5'", FIVE.replace("\nThis paragraph shall not apply to Base Layer NBFCs.", ""), docId);
        CarveOuts.Report r = carveOuts.scan(docId);
        assertEquals(0, r.sentences());
        assertEquals(0, jdbc.queryForObject("select count(*) from obligation_carve_out where document_id = ?", Integer.class, docId));
        assertEquals("inherited", jdbc.queryForObject("select applicability_from from obligation where code = ?", String.class, clauseCode));
        assertNotNull(obligation(register("{\"entityType\":\"NBFC\",\"layer\":\"Base Layer\"}"), clauseCode), "it covers Base Layer NBFCs again");
        assertEquals("editor", jdbc.queryForObject("select applicability_from from obligation where code = ?", String.class, bigCode),
                "the editor's own rule comes back as the editor's, not the document's");
        assertEquals(json.readTree(editorRule), json.readTree(jdbc.queryForObject("select applicability::text from obligation where code = ?",
                String.class, bigCode)));
        jdbc.update("update paragraph set body = ? where document_id = ? and no = '5'", FIVE, docId);
    }

    // ---------- E2 annex PDFs ----------

    @Test
    @Order(7)
    void annexPdfsAreReadIntoTheDocumentAndFailuresAreKept() throws Exception {
        long id = jdbc.queryForObject("""
                insert into document (regulator_id, code, external_id, doc_type, title, issued_on, effective_on, source_url, published)
                select id, ?, '99901', 'Master Direction', 'Master Direction - Large Exposures (TEST DATA)', date '2026-11-03',
                       date '2026-11-03', ?, true from regulator where code = 'RBI' returning id""", Long.class, ANNEX_DOC, PAGE_URL);
        RbiPageParser.Page page = RbiPageParser.parse(PAGE, PAGE_URL);
        tx.executeWithoutResult(s -> importer.store(documents.findById(id).orElseThrow(), page));
        tx.executeWithoutResult(s -> new ParagraphVersions(jdbc).ensure(id));

        Map<String, Object> run = importer.reread(List.of(ANNEX_DOC));
        assertEquals(1, ((Number) run.get("read")).intValue(), run.toString());
        assertEquals(1, ((Number) run.get("annexesLoaded")).intValue(), run.toString());
        assertEquals(3, ((Number) run.get("annexesFailed")).intValue(), run.toString());
        assertFalse(pages.files.contains(A2), "a file on another host is never fetched");

        Map<String, String> statusByUrl = new HashMap<>();
        jdbc.query("select url, text_status from document_annex where document_id = ?", rs -> { statusByUrl.put(rs.getString(1), rs.getString(2)); }, id);
        assertEquals(Map.of(A1, "Loaded", A2, "Not allowed", A3, "Too large", A4, "Failed"), statusByUrl);
        assertTrue(jdbc.queryForObject("select error from document_annex where url = ?", String.class, A4).contains("HTTP 500"));

        List<Map<String, Object>> annex = jdbc.queryForList("""
                select c.code, c.name, p.no, p.body from paragraph p join chapter c on c.id = p.chapter_id where c.document_id = ? and c.name like 'Annex%'
                 order by p.sort_order""", id);
        assertEquals(List.of("Annex I", "1", "2", "2.1", "3"), annex.stream().map(m -> m.get("no")).toList());
        assertEquals("a1", annex.get(0).get("code"));
        assertEquals("Annex I", annex.get(0).get("name"));
        assertEquals(5, jdbc.queryForObject("select count(*) from paragraph_version where document_id = ? and address like 'a1/%'", Integer.class, id),
                "annex paragraphs get versions like any other");

        JsonNode detail = read(mvc.perform(get("/api/documents/" + ANNEX_DOC)).andExpect(status().isOk()));
        boolean hasAnnex = false;
        for (JsonNode c : detail.get("chapters")) hasAnnex |= c.get("name").asText().equals("Annex I");
        assertTrue(hasAnnex);
        ParagraphIndex index = tx.execute(s -> ParagraphIndex.of(documents.findById(id).orElseThrow()));
        assertEquals("Annex I, 2.1", index.resolve("Annex I/2.1").address());
        assertEquals("Annex I/3", index.resolve("Annex I, para 3").label());

        // Reading again fetches only what didn't load; the loaded annex isn't read twice.
        pages.files.clear();
        importer.reread(List.of(ANNEX_DOC));
        assertFalse(pages.files.contains(A1));
        assertFalse(pages.files.contains(A3), "a file too large is not fetched again");
        assertTrue(pages.files.contains(A4), "a failed one is tried again");
        assertEquals(1, jdbc.queryForObject("select count(*) from chapter where document_id = ? and name = 'Annex I'", Integer.class, id));
    }

    // ---------- E8 public accuracy ----------

    @Test
    @Order(8)
    void publicAccuracyIsCachedAndHoldsNoPerPersonData() throws Exception {
        accuracy.forget();
        String fiuCode = code(FIU_TITLE);
        jdbc.update("update obligation set review_state = 'reviewed', reviewed_by = 'asha.secret', reviewed_at = now() where code = ?", fiuCode);
        jdbc.update("insert into error_report (obligation_code, message, type, status) values (?, ?, 'date_or_deadline', 'received')",
                fiuCode, "The deadline looks wrong to me, reader.secret@example.com");
        ResultActions res = mvc.perform(get("/api/accuracy")).andExpect(status().isOk());
        String cache = res.andReturn().getResponse().getHeader("Cache-Control");
        assertNotNull(cache);
        assertTrue(cache.contains("max-age=600") && cache.contains("public"), cache);
        JsonNode a = read(res);
        for (String k : List.of("measuredOn", "linesByLabel", "gate", "metrics", "reportsThisMonth", "labelledByAi", "auditErrorRate30d"))
            assertTrue(a.has(k), k + " in " + a);
        assertTrue(a.get("labelledByAi").asBoolean());
        assertTrue(a.at("/linesByLabel/REVIEWED").asInt() >= 1);
        assertTrue(a.at("/reportsThisMonth/received").asInt() >= 1);
        assertEquals("date_or_deadline", a.at("/reportsThisMonth/topType").asText());
        assertEquals("A date or deadline is wrong", a.at("/reportsThisMonth/topTypeLabel").asText());
        assertTrue(a.at("/gate/line").isTextual());
        assertTrue(a.at("/metrics/undatedPercent").isNumber());
        String body = a.toString();
        for (String secret : List.of("asha", "editor1", "reader.secret", "reviewedBy", "contact", "lastBackfill"))
            assertFalse(body.contains(secret), "no per-person data: " + secret);

        int received = a.at("/reportsThisMonth/received").asInt();
        jdbc.update("insert into error_report (obligation_code, message, type, status) values (?, ?, 'other', 'fixed')", fiuCode, "Another report on it.");
        assertEquals(received, read(mvc.perform(get("/api/accuracy"))).at("/reportsThisMonth/received").asInt(), "kept for 10 minutes");
        accuracy.forget();
        JsonNode fresh = read(mvc.perform(get("/api/accuracy")));
        assertEquals(received + 1, fresh.at("/reportsThisMonth/received").asInt());
        assertEquals(1, fresh.at("/reportsThisMonth/fixed").asInt());
    }

    @Test
    @Order(9)
    void theNewTablesAndChecksAreInPlace() {
        assertEquals(List.of("carve_out", "definition_changed"), List.of(
                jdbc.queryForObject("select 'carve_out' where exists (select 1 from pg_constraint where conname = 'obligation_applicability_from_check' "
                        + "and pg_get_constraintdef(oid) like '%carve_out%')", String.class),
                jdbc.queryForObject("select 'definition_changed' where exists (select 1 from pg_constraint where conname = 'obligation_reopened_reason_check' "
                        + "and pg_get_constraintdef(oid) like '%definition_changed%')", String.class)));
        assertEquals(1, jdbc.queryForObject("select count(*) from pg_constraint where conname = 'obligation_review_verdict_check'", Integer.class),
                "replaced, not doubled");
        assertThrows(Exception.class, () -> jdbc.update("update obligation set applicability_from = 'guess' where code = 'ai-st-old'"));
    }
}
