package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.ai.AiResult;
import com.eqomply.rbisimplify.ai.Simplifier;
import com.eqomply.rbisimplify.digest.Digest;
import com.eqomply.rbisimplify.digest.DigestComposer;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.ingest.rbi.RbiImportService;
import com.eqomply.rbisimplify.ingest.rbi.RbiPageParser;
import com.eqomply.rbisimplify.jobs.AiSimplifyJob;
import com.eqomply.rbisimplify.jobs.BackfillDutyDatesJob;
import com.eqomply.rbisimplify.jobs.JobResult;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import com.eqomply.rbisimplify.jobs.JobRunner;
import com.eqomply.rbisimplify.jobs.ScanDutySentencesJob;
import com.eqomply.rbisimplify.match.MatchService;
import com.eqomply.rbisimplify.match.ProfileMatch;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * C2, C3, C4 and C13 on a fresh install: the duty-sentence scan and editors' dispositions, extraction incomplete in the
 * trust gate and the weekly email, duties that are not the entity's leaving the register, the three-date backfill, and
 * older class names read in who a document covers and in the matcher.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CompletenessIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final String DOC = "md-complete";
    static final String[] PARAS = {
            "These Directions shall come into force on January 1, 2027.",
            "An NBFC shall have a Board-approved fraud policy.",
            "An NBFC shall report every fraud to the Reserve Bank within 14 days.",
            "An NBFC shall train its staff on fraud risks every year. An NBFC shall keep a register of the training given.",
            "The Reserve Bank shall publish the list of fraud-prone sectors.",
            "An NBFC shall appoint a fraud monitoring officer.",
            "The borrower shall report a fraud to the NBFC at once.",
            "An NBFC should note that the scheme is voluntary."};

    static final AiResult.Duty POLICY = new AiResult.Duty("Have a Board-approved fraud policy", "The Board approves a fraud policy.",
            List.of("2"), "", "policy", List.of("board"), PARAS[1]);
    static final AiResult.Duty REPORT = new AiResult.Duty("Report frauds to RBI within 14 days", "Report each fraud within 14 days.",
            List.of("3"), "within 14 days", "return", List.of(), PARAS[2]);
    static final AiResult.Duty TRAIN = new AiResult.Duty("Train staff on fraud risks every year", "Train the staff yearly.",
            List.of("4"), "", "process", List.of(), "An NBFC shall train its staff on fraud risks every year.");
    /** RBI's own duty, which the AI calls the entity's: the rules read RBI's sentence. */
    static final AiResult.Duty PUBLISH = new AiResult.Duty("Publish the list of fraud-prone sectors", "RBI publishes the list.",
            List.of("5"), "", "disclosure", List.of(), PARAS[4], "entity");

    static class FakeProvider implements Simplifier {
        volatile AiResult reading;
        @Override public boolean available() { return true; }
        @Override public String provider() { return "fake"; }
        @Override public String model() { return "fake-model"; }
        @Override public Answer simplify(String system, String user) { return new Answer(reading, "Done", "fake-model", 100, 20); }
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
    @Autowired ObjectMapper json;
    @Autowired TrustGate gate;
    @Autowired DigestComposer digest;
    @Autowired TransactionTemplate tx;
    @Autowired DocumentRepository documents;
    @Autowired RbiImportService importer;
    @Autowired MatchService match;

    @BeforeEach
    void loadOnce() {
        if (jdbc.queryForObject("select count(*) from document where code = ?", Integer.class, DOC) > 0) return;
        long doc = jdbc.queryForObject("""
                insert into document (regulator_id, code, doc_type, title, issued_on, effective_on, text_status, published)
                select id, ?, 'Master Direction', 'Fraud Directions to complete', date '2026-12-01', date '2026-12-01', 'Loaded', true
                  from regulator where code = 'RBI' returning id""", Long.class, DOC);
        long ch = jdbc.queryForObject("insert into chapter (document_id, code, name, sort_order) values (?, 'c1', 'Chapter I', 1) returning id",
                Long.class, doc);
        for (int i = 0; i < PARAS.length; i++)
            jdbc.update("insert into paragraph (chapter_id, document_id, no, body, sort_order) values (?, ?, ?, ?, ?)", ch, doc, String.valueOf(i + 1), PARAS[i], i + 1);
        provider.reading = new AiResult(AiResult.uncited("Fraud directions."), "", List.of(POLICY, REPORT, TRAIN, PUBLISH), List.of());
        JobResult r = jobs.runAndWait(AiSimplifyJob.ID, Trigger.MANUAL, "editor1", Map.of(AiSimplifyJob.DOCUMENTS, DOC));
        assertEquals(JobResult.Outcome.SUCCEEDED, r.outcome(), r::toString);
    }

    JsonNode read(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    JsonNode getJson(String url) throws Exception {
        return read(mvc.perform(get(url).with(user("editor1"))).andExpect(status().isOk()));
    }

    ResultActions decide(long id, Object body) throws Exception {
        return mvc.perform(post("/api/admin/documents/" + DOC + "/duty-sentences/" + id + "/disposition").with(user("editor1")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    String code(String title) {
        return jdbc.queryForObject("select code from obligation where title = ?", String.class, title);
    }

    long sentence(String startsWith) {
        return jdbc.queryForObject("select id from duty_sentence where sentence like ?", Long.class, startsWith + "%");
    }

    @Test
    @Order(1)
    void theScanFindsPossibleMissedDutiesAndTheGateAndTheEmailHoldTheDocumentBack() throws Exception {
        JobResult scan = jobs.runAndWait(ScanDutySentencesJob.ID, Trigger.MANUAL, "editor1", Map.of(ScanDutySentencesJob.DOCUMENTS, DOC));
        assertEquals(JobResult.Outcome.SUCCEEDED, scan.outcome(), scan::toString);
        assertEquals(3, scan.details().get("open"), scan.summary());

        JsonNode page = getJson("/api/admin/documents/" + DOC + "/duty-sentences");
        assertEquals(8, page.get("items").size(), "the commencement sentence sets no duty");
        assertEquals(6, page.get("total").asInt(), "the entity's sentences");
        assertEquals(3, page.get("matched").asInt());
        assertEquals(2, page.get("notEntity").asInt(), "RBI's and the borrower's");
        assertTrue(page.get("incomplete").asBoolean());
        Map<String, JsonNode> bySentence = new HashMap<>();
        page.get("items").forEach(i -> bySentence.put(i.get("sentence").asText(), i));
        assertEquals("covered", bySentence.get(PARAS[1]).get("disposition").asText());
        assertEquals(code(POLICY.title()), bySentence.get(PARAS[1]).get("obligationCode").asText());
        assertEquals("covered", bySentence.get(PARAS[4]).get("disposition").asText(), "RBI's sentence has its (non-entity) duty");
        assertEquals("rbi", bySentence.get(PARAS[4]).get("bearer").asText());
        JsonNode borrower = bySentence.get(PARAS[6]);
        assertEquals("no_duty", borrower.get("disposition").asText());
        assertEquals("not_entity_duty", borrower.get("reasonCode").asText());
        assertEquals("customer", borrower.get("bearer").asText());
        JsonNode register = bySentence.get("An NBFC shall keep a register of the training given.");
        assertEquals("open", register.get("disposition").asText());
        assertEquals("4", register.get("para").asText());
        assertEquals("Para 4", register.get("address").asText());
        assertEquals(PARAS[3].indexOf("An NBFC shall keep"), register.get("start").asInt());
        assertEquals(3, getJson("/api/admin/documents/" + DOC + "/duty-sentences?state=open").get("items").size());

        TrustGate.Metrics m = gate.metrics();
        assertEquals(List.of(DOC), m.documentsIncompleteCodes());
        assertEquals(3, m.openDutySentences());
        assertTrue(gate.state().reasons().stream().anyMatch(x -> x.contains("1 document has duty sentences with no duty or reason yet (3 sentences)")),
                gate.state().reasons()::toString);

        Digest d = digest.startRun().compose(json.readTree("{\"entityType\":\"NBFC\"}"), Instant.parse("2020-01-01T00:00:00Z"), null);
        assertTrue(d.changes().stream().noneMatch(c -> DOC.equals(c.documentCode())), "an incomplete document is left out of the email");
        assertEquals(1, d.incompleteLeftOut());
    }

    @Test
    @Order(2)
    void editorsSettleEachSentenceAndTheDocumentIsComplete() throws Exception {
        // The frontend adds the duty first, then says the sentence is settled by it: no second duty.
        long register = sentence("An NBFC shall keep a register");
        JsonNode added = read(mvc.perform(post("/api/admin/documents/" + DOC + "/duties").with(user("editor1")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("title", "Keep a register of training",
                        "para", "4", "quote", "An NBFC shall keep a register of the training given."))))
                .andExpect(status().isCreated()));
        String newCode = added.get("code").asText();
        JsonNode v = read(decide(register, Map.of("disposition", "added", "obligationCode", newCode)).andExpect(status().isOk()));
        assertEquals("added", v.get("disposition").asText());
        assertEquals(newCode, v.get("obligationCode").asText());
        assertEquals("editor1", v.get("decidedBy").asText());
        assertEquals(1, (int) jdbc.queryForObject("select count(*) from obligation where source = 'editor' and code like 'ed-md-complete-%'", Integer.class));

        // Without a code, "added" adds the duty with the sentence as its exact quote.
        long officer = sentence("An NBFC shall appoint");
        decide(officer, Map.of("disposition", "added")).andExpect(status().isBadRequest());
        JsonNode made = read(decide(officer, Map.of("disposition", "added", "title", "Appoint a fraud monitoring officer", "dutyType", "process"))
                .andExpect(status().isOk()));
        String officerCode = made.get("obligationCode").asText();
        assertTrue(officerCode.startsWith("ed-" + DOC + "-"));
        assertEquals(PARAS[5], jdbc.queryForObject("select quote from obligation where code = ?", String.class, officerCode));
        assertEquals(2, (int) jdbc.queryForObject("select count(*) from obligation where source = 'editor' and code like 'ed-md-complete-%'", Integer.class));

        long voluntary = sentence("An NBFC should note");
        decide(voluntary, Map.of("disposition", "no_duty")).andExpect(status().isBadRequest());
        decide(voluntary, Map.of("disposition", "no_duty", "reasonCode", "other")).andExpect(status().isBadRequest());
        decide(voluntary, Map.of("disposition", "covered", "obligationCode", "nope")).andExpect(status().isBadRequest());
        decide(voluntary, Map.of("disposition", "maybe")).andExpect(status().isBadRequest());
        JsonNode explained = read(decide(voluntary, Map.of("disposition", "no_duty", "reasonCode", "explains_only")).andExpect(status().isOk()));
        assertEquals("It explains, defines or gives background", explained.get("reasonLabel").asText());

        JsonNode page = getJson("/api/admin/documents/" + DOC + "/duty-sentences");
        assertFalse(page.get("incomplete").asBoolean(), "a rescan keeps the editors' decisions");
        assertEquals(page.get("total").asInt(), page.get("matched").asInt());
        assertEquals(0, gate.metrics().documentsIncomplete());
        assertEquals(1, (int) jdbc.queryForObject("select count(*) from audit_log where action = 'duty_sentence_no_duty'", Integer.class));

        // A decision naming a duty that is later retired opens its sentence again.
        jdbc.update("update obligation set retired_at = now() where code = ?", officerCode);
        assertTrue(getJson("/api/admin/documents/" + DOC + "/duty-sentences").get("incomplete").asBoolean());
        jdbc.update("update obligation set retired_at = null where code = ?", officerCode);
        assertFalse(getJson("/api/admin/documents/" + DOC + "/duty-sentences").get("incomplete").asBoolean());
        mvc.perform(get("/api/admin/documents/nope/duty-sentences").with(user("editor1"))).andExpect(status().isNotFound());
    }

    @Test
    @Order(3)
    void aDutyThatIsNotTheEntitysLeavesTheRegisterButStaysForEditors() throws Exception {
        String publish = code(PUBLISH.title());
        assertEquals("rbi", jdbc.queryForObject("select bearer from obligation where code = ?", String.class, publish));
        assertEquals("rules", jdbc.queryForObject("select bearer_from from obligation where code = ?", String.class, publish));
        JsonNode view = getJson("/api/view?archive=false");
        List<String> codes = new ArrayList<>();
        view.get("obligations").forEach(o -> codes.add(o.get("code").asText()));
        assertFalse(codes.contains(publish), "out of the register");
        assertTrue(codes.contains(code(POLICY.title())));
        view.get("obligations").forEach(o -> { if (o.get("code").asText().equals(code(POLICY.title()))) assertEquals("entity", o.get("bearer").asText()); });

        JsonNode risk = getJson("/api/admin/review/queue?document=" + DOC);
        List<String> queued = new ArrayList<>();
        risk.get("items").forEach(i -> queued.add(i.get("code").asText()));
        assertFalse(queued.contains(publish), "not in the review queue");
        JsonNode docMode = getJson("/api/admin/review/queue?mode=document&document=" + DOC + "&size=50");
        JsonNode item = null;
        for (JsonNode i : docMode.get("items")) if (i.get("code").asText().equals(publish)) item = i;
        assertNotNull(item, "listed when working through the document");
        assertEquals("rbi", item.get("bearer").asText());
        int total = docMode.at("/progress/total").asInt();

        // An editor says it is the entity's after all: the bearer is locked and the duty is back in the register.
        JsonNode edited = read(mvc.perform(post("/api/admin/obligations/" + publish + "/verdict").with(user("editor1")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("verdict", "edit", "reasonCode", "other",
                        "note", "The NBFC publishes it too.", "changes", Map.of("bearer", "entity"))))).andExpect(status().isOk()));
        assertEquals("pending", edited.get("secondCheck").asText(), "changing who must do it is a change of meaning");
        assertTrue(edited.at("/item/lockedFields").toString().contains("bearer"));
        assertEquals("entity", edited.at("/item/bearer").asText());
        assertEquals(total + 1, getJson("/api/admin/review/queue?mode=document&document=" + DOC).at("/progress/total").asInt());
        mvc.perform(post("/api/admin/obligations/" + code(TRAIN.title()) + "/verdict").with(user("editor1")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"verdict\":\"edit\",\"reasonCode\":\"other\",\"note\":\"x\",\"changes\":{\"bearer\":\"bank\"}}"))
                .andExpect(status().isBadRequest());

        // The other way: an editor says the training duty is the customer's. Until another editor agrees it stays in the
        // register, labelled as waiting; once the second check passes it leaves.
        String train = code(TRAIN.title());
        JsonNode away = read(mvc.perform(post("/api/admin/obligations/" + train + "/verdict").with(user("editor1")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("verdict", "edit", "reasonCode", "not_entity_duty",
                        "changes", Map.of("bearer", "customer"))))).andExpect(status().isOk()));
        assertEquals("pending", away.get("secondCheck").asText());
        List<String> during = new ArrayList<>();
        getJson("/api/view?archive=false").get("obligations").forEach(o -> during.add(o.get("code").asText()));
        assertTrue(during.contains(train), "one editor's word doesn't take it out of the register");
        mvc.perform(post("/api/admin/obligations/" + train + "/verdict").with(user("editor2")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"verdict\":\"second_check_pass\"}")).andExpect(status().isOk());
        List<String> after = new ArrayList<>();
        getJson("/api/view?archive=false").get("obligations").forEach(o -> after.add(o.get("code").asText()));
        assertFalse(after.contains(train), "out once a second editor agrees");
    }

    @Test
    @Order(4)
    void theBackfillSetsThreeDatesAndReadsBearersItHasNotRead() {
        String report = code(REPORT.title());
        jdbc.update("update obligation set in_force_from = null, first_due_on = null, issued_on = null where document_id = (select id from document where code = ?)", DOC);
        // An older AI duty whose bearer was never read: the backfill reads it from its sentence.
        jdbc.update("""
                update obligation set bearer = 'entity', bearer_from = null, quote = 'The Reserve Bank shall publish the list of fraud-prone sectors.',
                       review_state = 'unchecked', reviewed_by = null, reviewed_at = null, second_check = null, second_check_reason = null
                 where code = ?""", report);
        // The same sentence on a duty an editor checked: it stays the entity's, for an editor to decide.
        String policy = code(POLICY.title());
        jdbc.update("""
                update obligation set bearer = 'entity', bearer_from = null, quote = 'The Reserve Bank shall publish the list of fraud-prone sectors.',
                       review_state = 'reviewed', reviewed_by = 'editor1', reviewed_at = now() where code = ?""", policy);
        JobResult r = jobs.runAndWait(BackfillDutyDatesJob.ID, Trigger.MANUAL, "editor1", Map.of());
        assertEquals(JobResult.Outcome.SUCCEEDED, r.outcome(), r::toString);
        assertEquals(java.sql.Date.valueOf("2027-01-01"), jdbc.queryForObject("select in_force_from from obligation where code = ?", java.sql.Date.class,
                code(POLICY.title())), "the commencement sentence");
        assertEquals(java.sql.Date.valueOf("2026-12-01"), jdbc.queryForObject("select issued_on from obligation where code = ?", java.sql.Date.class,
                code(POLICY.title())));
        assertEquals("rbi", jdbc.queryForObject("select bearer from obligation where code = ?", String.class, report));
        assertEquals("entity", jdbc.queryForObject("select bearer from obligation where code = ?", String.class, code(PUBLISH.title())),
                "an editor's bearer stands");
        assertEquals("entity", jdbc.queryForObject("select bearer from obligation where code = ?", String.class, policy),
                "a checked duty is not moved out of the register by the rules");
        assertEquals(1, r.details().get("bearersKeptChecked"));
        assertTrue(((Number) r.details().get("inForceAhead")).intValue() >= 0);
        JobResult again = jobs.runAndWait(BackfillDutyDatesJob.ID, Trigger.MANUAL, "editor1", Map.of());
        assertEquals(0, again.details().get("datesChanged"), "idempotent");
        assertEquals(0, again.details().get("bearersRead"));
    }

    @Test
    @Order(5)
    void olderClassNamesAreReadInWhoADocumentCoversAndByTheMatcher() throws Exception {
        assertEquals(17, (int) jdbc.queryForObject("select count(*) from entity_class_alias", Integer.class));
        assertEquals(0, (int) jdbc.queryForObject("""
                select count(*) from entity_class_alias a where not exists (select 1 from entity_type t where t.code = a.new_entity_type_code)""",
                Integer.class), "only codes that exist");
        assertEquals("[\"Middle Layer\", \"Upper Layer\"]", jdbc.queryForObject("select layers::text from entity_class_alias where old_name = 'NBFC-D'", String.class));

        jdbc.update("""
                insert into document (regulator_id, code, doc_type, title, issued_on, applicability_from, published)
                select id, 'nt-classes', 'Notification', 'Deposit directions', date '2026-11-03', 'pending', true from regulator where code = 'RBI'""");
        String html = """
                <html><body><main><h2>Deposit directions</h2><table><tr><td>
                <p>RBI/2026-27/302</p><p>November 3, 2026</p><p>Madam / Dear Sir,</p>
                <p>1. These Directions shall apply to NBFC-D and HFCs.</p>
                <p>2. Every such NBFC shall report its deposits every quarter.</p>
                <p>Yours faithfully,</p></td></tr></table></main></body></html>""";
        RbiPageParser.Page page = RbiPageParser.parse(html, "https://www.rbi.org.in/Scripts/NotificationUser.aspx?Id=2");
        tx.executeWithoutResult(s -> importer.store(documents.findByCode("nt-classes").orElseThrow(), page));
        Document d = tx.execute(s -> documents.findByCode("nt-classes").orElseThrow());
        assertEquals("text", d.applicabilityFrom);
        assertEquals("[\"Middle Layer\",\"Upper Layer\"]", d.applicability.at("/all/1/in").toString(), d.applicability.toString());
        assertTrue(d.reason.contains("NBFC-D: Deposit taking NBFCs are in the Middle Layer"), d.reason);

        ProfileMatch base = match.forProfile(Map.of("entityType", "NBFC", "layer", "Base Layer")).orElseThrow();
        ProfileMatch middle = match.forProfile(Map.of("entityType", "NBFC", "layer", "Middle Layer")).orElseThrow();
        assertFalse(base.applies(d.applicability));
        assertTrue(middle.applies(d.applicability));
        JsonNode oldRule = json.readTree("{\"attr\":\"entityType\",\"is\":\"NBFC-D\"}");
        assertTrue(middle.matches(oldRule), "a rule naming an old class reads it as today's type");
        assertFalse(match.forProfile(Map.of("entityType", "SCB")).orElseThrow().matches(oldRule));
        assertEquals(LocalDate.of(2026, 11, 3), d.issuedOn);
    }
}
