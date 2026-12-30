package com.eqomply.rbisimplify.trust;

import com.eqomply.rbisimplify.ai.AiResult;
import com.eqomply.rbisimplify.ai.AiSimplifyService;
import com.eqomply.rbisimplify.ai.Simplifier;
import com.eqomply.rbisimplify.document.*;
import com.eqomply.rbisimplify.document.Dtos.*;
import com.eqomply.rbisimplify.obligation.*;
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
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A fresh install on a real PostgreSQL: every migration, then the seed pack, then the trust backfill, on 26 Dec 2026.
 * The quote gate here fails the build if any stored quote is not in the text of the paragraphs it cites.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class TrustIntegrationTest {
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
    @Autowired ViewService views;
    @Autowired DocumentStatusService statuses;
    @Autowired DocumentRepository documents;
    @Autowired ObligationRepository obligations;
    @Autowired TrustBackfill backfill;
    @Autowired AiSimplifyService ai;
    @Autowired TransactionTemplate tx;
    @Autowired MockMvc mvc;

    private Map<String, DocumentSummary> byCode(View v) {
        return v.documents().stream().collect(Collectors.toMap(DocumentSummary::code, d -> d));
    }

    @Test
    void masterCircularsMatchRbisPages() {
        Map<String, Long> kinds = views.view(Map.of()).documents().stream().filter(d -> d.type().equals("Master Circular"))
                .collect(Collectors.groupingBy(DocumentSummary::statusKind, Collectors.counting()));
        assertEquals(43L, kinds.get("WITHDRAWN"));
        assertEquals(20L, kinds.get("SUPERSEDED"));
        assertEquals(7L, kinds.get("IN_FORCE"));
        DocumentSummary first = byCode(views.view(Map.of())).get("mc-12365");
        assertEquals("mc-12468", first.endedBy().code(), "ended by the next edition, not the latest");
        assertEquals(LocalDate.of(2023, 4, 1), first.endedOn());
        DocumentSummary withdrawn = byCode(views.view(Map.of())).get("mc-12484");
        assertEquals("On RBI's list of withdrawn circulars", withdrawn.endedNote());
        assertNull(withdrawn.endedOn(), "the date is not confirmed");
        assertFalse(withdrawn.live());
    }

    @Test
    void noticesAreNotATypeOfEndAndRepealsLandOnTheirDirections() {
        assertEquals(0, jdbc.queryForObject("select count(*) from document where doc_type = 'Withdrawn'", Integer.class));
        assertEquals(16, jdbc.queryForObject("select count(*) from document where doc_type = 'Notification' and code like 'nt-%'", Integer.class));
        Map<String, DocumentSummary> docs = byCode(views.view(Map.of()));
        assertEquals("REPEALED", docs.get("md-13204").statusKind());
        assertEquals("nt-13192", docs.get("md-13204").endedBy().code());
        assertTrue(docs.get("md-13146").live(), "repealed only from 1 Apr 2027");
        assertEquals(LocalDate.of(2027, 4, 1), docs.get("md-13146").endedOn());
        assertEquals("In force from 1 Apr 2027", docs.get("nt-13396").status());
        DocumentSummary old = docs.get("old");
        assertEquals("Master Direction", old.type());
        assertEquals("REPEALED", old.statusKind());
        assertEquals("wd", old.endedBy().code());
        assertEquals("Repealed", old.statusNote(), "the old free text stays as a note");
        assertEquals("DRAFT", docs.get("shareDraft").statusKind());
        assertEquals("In force from 1 Jan 2027", docs.get("rbcA2").status());
        assertEquals(LocalDate.of(2026, 7, 1), docs.get("reg").updatedAsOn());
        assertEquals("Repealed by", views.detail("md-13204", Map.of()).links().stream()
                .filter(l -> l.code().equals("nt-13192")).findFirst().orElseThrow().relation());
    }

    @Test
    void theRegisterHoldsOnlyLiveObligations() {
        View v = views.view(Map.of());
        Map<String, DocumentSummary> docs = byCode(v);
        assertFalse(v.obligations().isEmpty());
        for (ObligationView o : v.obligations()) {
            assertTrue(o.live(), o.code());
            assertTrue(docs.get(o.documentCode()).live(), o.code() + " belongs to a document that no longer applies");
            assertNotEquals("takes_effect", o.due().kind(), o.code());
        }
        assertTrue(v.events().stream().anyMatch(e -> e.obligationCode() != null), "rules that take effect are events");
        assertTrue(v.events().stream().anyMatch(e -> e.documentCode().equals("rbcA2") && e.obligationCode() == null));
        View archive = views.view(Map.of(), true);
        assertTrue(archive.obligations().size() > v.obligations().size());
        assertTrue(archive.obligations().stream().anyMatch(o -> !o.live()));
    }

    @Test
    void anEndedDocumentStillListsItsObligationsAsNotLive() {
        String code = jdbc.queryForObject("""
                select d.code from document d where d.end_kind = 'Superseded'
                   and exists (select 1 from obligation o where o.document_id = d.id) order by d.code limit 1""", String.class);
        DocumentDetail detail = views.detail(code, Map.of());
        assertFalse(detail.obligations().isEmpty());
        assertTrue(detail.obligations().stream().noneMatch(ObligationView::live));
        String by = detail.document().endedBy().code();
        assertTrue(views.changes(by).stream().anyMatch(c -> c.kind().equals("retired")), "the newer edition retired them");
    }

    @Test
    void quoteGate_everyStoredQuoteIsInTheTextItCites() {
        assertEquals(List.of(), backfill.quotesNotInText());
        List<ObligationView> shown = views.view(Map.of(), true).obligations().stream().filter(o -> o.quote() != null).toList();
        assertFalse(shown.isEmpty());
        for (ObligationView o : shown) {
            assertEquals("RBI_TEXT", o.quoteTag());
            assertTrue(obligations.findByCode(o.code()).orElseThrow().quoteVerified, o.code());
        }
    }

    @Test
    void seedQuotesAreRbisWordsOrNothing() {
        for (String c : List.of("o1", "o3", "o4", "o6", "o8", "o9", "o10", "o11", "o12", "o13", "o15", "o16", "o17", "o18", "o19"))
            assertNull(obligations.findByCode(c).orElseThrow().quote, c);
        for (String c : List.of("o2", "o5", "o7", "o14"))
            assertTrue(obligations.findByCode(c).orElseThrow().quoteVerified, c + " is RBI's text and passes the check");
        Obligation o7 = obligations.findByCode("o7").orElseThrow();
        assertEquals(ReviewState.REVIEWED, o7.reviewState, "written by an editor");
    }

    @Test
    void everyObligationHasADueRule() {
        assertEquals(0, jdbc.queryForObject("select count(*) from obligation where due_kind is null", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from obligation where steps::text like '%\"Due:%'", Integer.class));
        Obligation o1 = obligations.findByCode("o1").orElseThrow();
        assertEquals(DueKind.FIXED, o1.dueKind, "an editor's due date is a fixed deadline");
        assertEquals(LocalDate.of(2026, 12, 31), o1.dueOn);
        assertTrue(backfill.runNow().dueRulesRead().isEmpty(), "a second run has nothing left to do");
    }

    private String liveAiCode(String title) {
        return jdbc.queryForObject("select o.code from obligation o join document d on d.id = o.document_id where d.code = 'kyc' "
                + "and o.source = 'ai' and o.retired_at is null and o.title = ?", String.class, title);
    }

    @Test
    void readingADocumentAgainKeepsItsObligationCodes() {
        AiResult first = new AiResult(AiResult.uncited("A summary."), "", List.of(
                new AiResult.Duty("Review risk categories every six months", "Plain.", List.of("41(1)"), "Every six months", "process", List.of()),
                new AiResult.Duty("Ask existing customers for PAN or Form 60", "Plain.", List.of("43"), "", "process", List.of())), List.of());
        tx.executeWithoutResult(s -> ai.store(documents.findByCode("kyc").orElseThrow(), new Simplifier.Answer(first, "Done", "m", 1, 1)));
        String review = liveAiCode("Review risk categories every six months");
        String pan = liveAiCode("Ask existing customers for PAN or Form 60");

        AiResult second = new AiResult(AiResult.uncited("A summary."), "", List.of(
                new AiResult.Duty("Review the risk categories every six months", "Plain, again.", List.of("41(1)"), "Every six months", "process", List.of()),
                new AiResult.Duty("Check sanctions lists daily", "Plain.", List.of("54"), "Daily", "process", List.of())), List.of());
        tx.executeWithoutResult(s -> ai.store(documents.findByCode("kyc").orElseThrow(), new Simplifier.Answer(second, "Done", "m", 1, 1)));

        assertEquals(review, liveAiCode("Review the risk categories every six months"), "the same duty keeps its code");
        Obligation dropped = obligations.findByCode(pan).orElseThrow();
        assertNotNull(dropped.retiredAt, "a dropped duty is retired, not deleted");
        String added = liveAiCode("Check sanctions lists daily");
        assertFalse(List.of(review, pan).contains(added));
        assertTrue(number(added) > Math.max(number(review), number(pan)), "a new duty gets a number never used before");
        assertEquals(DueFrequency.DAILY, obligations.findByCode(added).orElseThrow().dueFrequency);
        assertTrue(obligations.findByCode(review).orElseThrow().quoteVerified, "paragraph 41(1) is RBI's text");
        List<String> kinds = views.changes("kyc").stream().map(ChangeView::kind).toList();
        assertTrue(kinds.containsAll(List.of("added", "changed", "retired")), kinds.toString());
        assertTrue(views.detail("kyc", Map.of()).obligations().stream().noneMatch(o -> o.code().equals(pan)));
    }

    private static int number(String code) {
        return Integer.parseInt(code.substring(code.lastIndexOf('-') + 1));
    }

    @Test
    void anEditorReviewsAnObligation() throws Exception {
        mvc.perform(post("/api/admin/obligations/o8/review").with(user("editor1")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reviewed\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewState").value("reviewed"))
                .andExpect(jsonPath("$.reviewedBy").value("editor1"));
        assertEquals(1, jdbc.queryForObject("select count(*) from obligation_change c join obligation o on o.id = c.obligation_id "
                + "where o.code = 'o8' and c.kind = 'reviewed' and c.actor = 'editor1'", Integer.class));
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_log where entity = 'obligation' and entity_id = 'o8'", Integer.class));
        // o8 is on a theme RBI has penalised: high risk, so one editor's accept waits for a second editor (phase 2, C7).
        mvc.perform(get("/api/view")).andExpect(jsonPath("$.obligations[?(@.code == 'o8')].sourceTag.kind").value("SECOND_CHECK_PENDING"));
        mvc.perform(post("/api/admin/obligations/o8/verdict").with(user("editor2")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"verdict\": \"second_check_pass\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/view")).andExpect(jsonPath("$.obligations[?(@.code == 'o8')].sourceTag.reviewedBy").value("editor1"));
        mvc.perform(get("/api/admin/obligations").param("state", "unchecked").param("size", "5").with(user("editor1")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(5));
        mvc.perform(get("/api/admin/trust").with(user("editor1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.liveFromNotLiveDocuments").value(0))
                .andExpect(jsonPath("$.quotesShownNotVerified").value(0))
                .andExpect(jsonPath("$.quotesNotInText.length()").value(0));
        mvc.perform(post("/api/admin/obligations/o8/review").contentType(MediaType.APPLICATION_JSON).content("{\"reviewed\": true}"))
                .andExpect(status().is4xxClientError());
        mvc.perform(post("/api/admin/obligations/o8/review").with(user("editor1"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reviewed\": true}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/obligations/o8/review").with(user("editor1")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/obligations").param("state", "nonsense").with(user("editor1")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/trust")).andExpect(status().is4xxClientError());
        mvc.perform(post("/api/admin/obligations/o8/review").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reviewed\": true}"))
                .andExpect(status().is4xxClientError());
    }
}
