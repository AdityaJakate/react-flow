package com.eqomply.rbisimplify.faq;

import com.eqomply.rbisimplify.ingest.rbi.RbiImportProperties;
import com.eqomply.rbisimplify.ingest.rbi.RbiPageFetcher;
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

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RBI's FAQs on a fresh install: V49's seeded ARC FAQ equals what the parser reads from the page, links to the ARC
 * Directions follow their paragraphs, the reader and search show them, and the weekly FAQ step of the RBI import reads
 * the index and each page (served from the fixtures), at most once a week, and follows changed and removed pages.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FaqImporterIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final LocalDate TODAY = LocalDate.of(2026, 12, 26);
    static final String NO_QUESTIONS = "<h2>Date : Dec 12, 2019</h2><h2>A PDF only</h2><p><a href=\"/x.pdf\">PDF</a></p>";

    /** Serves RBI's FAQ pages from the fixtures, without pausing; an address not in {@link #pages} fails. */
    static class FixturePages extends RbiPageFetcher {
        final Map<String, String> pages = new ConcurrentHashMap<>();
        final List<String> urls = new ArrayList<>();

        FixturePages(RbiImportProperties props) { super(props); reset(); }

        void reset() {
            pages.clear();
            pages.put(FaqFixtures.INDEX_URL, FaqFixtures.index());
            pages.put(FaqFixtures.ARCS_URL, FaqFixtures.arcs());
            pages.put(FaqFixtures.NBFCS_URL, FaqFixtures.nbfcs());
            for (String id : List.of("68", "62", "126")) pages.put(FaqFixtures.INDEX_URL + "?Id=" + id, NO_QUESTIONS);
        }

        @Override
        public synchronized String fetch(String url, Duration timeout) {
            urls.add(url);
            String page = pages.get(url);
            if (page == null) throw new IllegalStateException("HTTP 500 from " + url);
            return page;
        }

        @Override
        public void pause() {}
    }

    @TestConfiguration
    static class Fixtures {
        @Bean @Primary
        Clock fixedClock() {
            return Clock.fixed(TODAY.atTime(1, 45).atZone(ZoneId.of("Asia/Kolkata")).toInstant(), ZoneId.of("Asia/Kolkata"));
        }

        @Bean @Primary
        FixturePages fixturePages(RbiImportProperties props) { return new FixturePages(props); }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired FaqImporter importer;
    @Autowired FaqLinkBackfill links;
    @Autowired FixturePages pages;

    @Test
    @Order(1)
    void theSeededArcFaqIsWhatTheParserReadsFromRbisPage() {
        List<ParsedFaqItem> parsed = FaqFixtures.arcsPage().items();
        List<ParsedFaqItem> seeded = jdbc.query("""
                select i.no, i.section, i.question, i.answer, i.citations::text from faq_item i join rbi_faq f on f.id = i.faq_id
                 where f.external_id = '179' order by i.sort_order""",
                (rs, n) -> new ParsedFaqItem(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), FaqStore.citations(rs.getString(5))));
        assertEquals(parsed, seeded, "V49 (from tools/faq/captures) and FaqPageParser (on the fixture made from the same capture) agree");
        assertEquals(List.of(Map.of("title", "All you wanted to know about ARCs", "issued_on", java.sql.Date.valueOf("2026-09-11"),
                "read_on", java.sql.Date.valueOf("2026-12-26"))), jdbc.queryForList("select title, issued_on, read_on from rbi_faq"));
    }

    @Test
    @Order(2)
    void linksFollowTheParagraphsWeHoldAndTheReaderShowsThem() throws Exception {
        long arc = jdbc.queryForObject("select id from document where source_url ilike '%BS_ViewMasDirections.aspx?id=12930'", Long.class);
        String code = jdbc.queryForObject("select code from document where id = ?", String.class, arc);
        assertEquals(List.of(), jdbc.queryForList("select para from faq_link where document_id = ? and para is not null", String.class, arc),
                "at start-up the fresh install holds no ARC paragraphs, so its links are to the document as a whole");

        long chapter = jdbc.queryForObject("insert into chapter (document_id, code, name, sort_order) values (?, 'II', 'Business', 1) returning id", Long.class, arc);
        for (String no : List.of("17", "18", "65")) {
            jdbc.update("insert into paragraph (chapter_id, document_id, no, body, sort_order) values (?, ?, ?, 'text', 1)", chapter, arc, no);
        }
        FaqLinkBackfill.Report report = links.runNow();
        assertEquals(16, report.items());
        assertTrue(report.links().get("rbi_cites") > 0);

        mvc.perform(get("/api/documents/" + code)).andExpect(status().isOk())
                .andExpect(jsonPath("$.faqs.byParagraph['17'][0].no").value("Q2"))
                .andExpect(jsonPath("$.faqs.byParagraph['17'][0].question").value("Q2. What constitute the permissible business activities for an ARC?"))
                .andExpect(jsonPath("$.faqs.byParagraph['17'][0].link.kind").value("rbi_cites"))
                .andExpect(jsonPath("$.faqs.byParagraph['17'][0].link.label").value("RBI text"))
                .andExpect(jsonPath("$.faqs.byParagraph['17'][0].faq.url").value(FaqFixtures.ARCS_URL))
                .andExpect(jsonPath("$.faqs.byParagraph['17'][0].faq.readOn").value("2026-12-26"))
                .andExpect(jsonPath("$.faqs.byParagraph['65'][0].no").value("Q10"))
                .andExpect(jsonPath("$.faqs.byParagraph['65'][0].link.matchedOn", endsWith("; we hold it as paragraph 65")))
                .andExpect(jsonPath("$.faqs.document[*].no", contains("Q5", "Q6", "Q8", "Q12")))
                .andExpect(jsonPath("$.faqs.byParagraph['18'][*].no", contains("Q2", "Q4")));
        mvc.perform(get("/api/documents/kyc")).andExpect(status().isOk())
                .andExpect(jsonPath("$.faqs.byParagraph").isEmpty())
                .andExpect(jsonPath("$.faqs.document").isEmpty());
    }

    @Test
    @Order(3)
    @SuppressWarnings("unchecked")
    void theWeeklyStepReadsTheIndexAndEachPageAndSearchFindsThem() throws Exception {
        Map<String, Object> result = importer.run();

        assertEquals(FaqFixtures.INDEX_URL, pages.urls.get(0));
        assertEquals(7, pages.urls.size(), "the index, then each of the 6 FAQs listed");
        assertEquals(6, result.get("pagesListed"));
        assertEquals(5, result.get("pagesRead"));
        assertEquals(1, result.get("pagesFailed"), "Id=61 answered with an error");
        assertEquals(3, result.get("pagesWithoutQuestions"));
        assertEquals(1, result.get("pagesAdded"));
        assertEquals(1, result.get("pagesChanged"), "the seeded ARC page carries no hash, so the first real read replaces it");
        assertEquals(28, result.get("itemsStored"));
        assertEquals("https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=61", ((List<Map<String, String>>) result.get("failed")).get(0).get("url"));
        assertEquals("Non-banking", jdbc.queryForObject("select department from rbi_faq where external_id = '92'", String.class));

        Map<String, Object> again = importer.run();
        assertEquals("2027-01-02", again.get("nextAttemptOn"));
        assertTrue(again.containsKey("links"), "links are rebuilt every night, read or not");
        assertEquals(7, pages.urls.size(), "RBI is read at most once a week");

        mvc.perform(get("/api/faqs").param("q", "microfinance not for profit")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].faq.externalId").value("92"))
                .andExpect(jsonPath("$.items[0].no").value("56"))
                .andExpect(jsonPath("$.items[0].snippet", containsString("<b>")))
                .andExpect(jsonPath("$.items[0].links[*].kind", everyItem(is("rbi_cites"))))
                .andExpect(jsonPath("$.items[0].links[*].documentCode", hasItem(anyOf(is("reg"), is("md-12965")))));
        mvc.perform(get("/api/faqs").param("faq", "179").param("limit", "100")).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(16))
                .andExpect(jsonPath("$.items[0].no").value("Q1"))
                .andExpect(jsonPath("$.items[15].no").value("Q16"));
        mvc.perform(get("/api/faqs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.pages[*].externalId", contains("179", "92")))
                .andExpect(jsonPath("$.pages[?(@.externalId == '92')].items", contains(12)));
        mvc.perform(get("/api/faqs").param("limit", "0")).andExpect(status().isBadRequest());

        mvc.perform(get("/api/admin/import/rbi").with(user("editor"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.faqs.indexUrl").value(FaqFixtures.INDEX_URL))
                .andExpect(jsonPath("$.faqs.lastAttemptOn").value("2026-12-26"))
                .andExpect(jsonPath("$.faqs.nextAttemptOn").value("2027-01-02"))
                .andExpect(jsonPath("$.faqs.lastRun.pagesListed").value(6))
                .andExpect(jsonPath("$.faqs.stored.pages").value(2))
                .andExpect(jsonPath("$.faqs.stored.items").value(28));
    }

    @Test
    @Order(4)
    void aLaterReadFollowsAChangedPageAndOneRbiNoLongerLists() {
        long unchangedPage = jdbc.queryForObject("select id from faq_item where question like '1. What is a Non-Banking%'", Long.class);
        jdbc.update("update import_cursor set value = ? where name = ?", TODAY.minusDays(7).toEpochDay(), FaqImporter.LAST_DAY);
        pages.pages.put(FaqFixtures.ARCS_URL, FaqFixtures.arcs().replace("ARCs can undertake only those functions", "ARCs may undertake only those functions"));
        pages.pages.put(FaqFixtures.INDEX_URL, FaqFixtures.index().replace("FAQDisplay.aspx?Id=92", "FAQDisplay.aspx?Id=999"));

        Map<String, Object> result = importer.run();

        assertEquals(1, result.get("pagesChanged"));
        assertEquals(1, result.get("pagesRemoved"), "Id=92 is no longer listed");
        assertEquals(0, jdbc.queryForObject("select count(*) from faq_item where id = ?", Integer.class, unchangedPage));
        assertEquals(1, jdbc.queryForObject("select count(*) from faq_item where answer like 'ARCs may undertake only those functions%'", Integer.class));
        assertEquals(16, result.get("itemsStored"));
        pages.reset();
    }
}
