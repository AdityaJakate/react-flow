package com.eqomply.rbisimplify.crosswalk;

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
import java.util.concurrent.atomic.AtomicInteger;

import static com.eqomply.rbisimplify.crosswalk.WithdrawnListSection.*;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The withdrawn-list step of the RBI import on a fresh install (V45 holds 140 rows of the Department of Regulation
 * section), with RBI's page served from the fixture: the first read matches V45's rows in place and adds the other two
 * sections, editors' and Master Direction rows stay, a second read the same day doesn't reach RBI, and a later read
 * follows rows RBI moved or removed.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class WithdrawnListImporterIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final LocalDate TODAY = LocalDate.of(2026, 12, 26);
    static final String PAGE = "https://www.rbi.org.in/Scripts/NotificationUserWithdrawnCircular.aspx";

    /** Serves the fixture for RBI's list page, without pausing, and counts the reads. */
    static class FixturePages extends RbiPageFetcher {
        final AtomicInteger reads = new AtomicInteger();
        final List<String> urls = new ArrayList<>();

        FixturePages(RbiImportProperties props) { super(props); }

        @Override
        public String fetch(String url, Duration timeout) throws Exception {
            reads.incrementAndGet();
            urls.add(url);
            return WithdrawnListParserTest.fixture();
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
    @Autowired WithdrawnListImporter importer;
    @Autowired FixturePages pages;

    @Test
    @Order(1)
    @SuppressWarnings("unchecked")
    void firstReadMatchesStoredRowsInPlaceAddsTheOtherSectionsAndLeavesOtherSourcesAlone() throws Exception {
        long kyc = jdbc.queryForObject("select id from document where code = 'kyc'", Long.class);
        long editorRow = insert("editor", "DoS.CO.PPG.SEC.1/11.01.005/2026-27", "Our own title", null);
        long annexRow = insert("md_annex", "DOR.CRE.REC.402/07-01-001/2025-26", null, kyc);
        long v45Row1 = listRowId("DOR.CRE.REC.402/07-01-001/2025-26");
        assertEquals(140, count("Department of Regulation"));

        Map<String, Object> result = importer.run();

        assertEquals(List.of(PAGE), pages.urls);
        Map<String, Object> sections = (Map<String, Object>) result.get("sections");
        assertEquals(new WithdrawnListImporter.SectionCounts(6, 0, 6, 0, 0, 0, 0, true), sections.get("Department of Regulation"),
                "all 6 rows match V45's rows; the 134 not read stay, as 6 of 140 looks like a cut page");
        assertEquals(new WithdrawnListImporter.SectionCounts(4, 4, 0, 0, 0, 0, 0, false), sections.get("RRA 2.0"));
        assertEquals(new WithdrawnListImporter.SectionCounts(5, 5, 0, 0, 0, 0, 0, false), sections.get("Department of Supervision"));
        assertFalse(result.containsKey("sectionsNotOnPage"));
        assertFalse(result.containsKey("error"));

        assertEquals(v45Row1, listRowId("DOR.CRE.REC.402/07-01-001/2025-26"), "matched rows keep their id");
        assertEquals(13297L, jdbc.queryForObject("select old_link_id from circular_crosswalk where id = ?", Long.class, v45Row1));
        assertEquals(140, count("Department of Regulation"));
        assertEquals(4, count("RRA 2.0"));
        assertEquals(5, count("Department of Supervision"));
        assertEquals("Department of Payment and Settlement Systems", jdbc.queryForObject(
                "select old_department from circular_crosswalk where source = 'withdrawn_list' and old_link_id = 11667", String.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from circular_crosswalk where source = 'withdrawn_list' and withdrawn_list_section <> 'Department of Regulation' and read_on <> ?",
                Integer.class, TODAY));
        assertEquals("Our own title", jdbc.queryForObject("select old_title from circular_crosswalk where id = ?", String.class, editorRow));
        assertEquals(kyc, jdbc.queryForObject("select to_document_id from circular_crosswalk where id = ?", Long.class, annexRow));

        assertEquals(Map.of("skipped", "RBI's list was already read today", "readOn", "2026-12-26"), importer.run());
        assertEquals(1, pages.reads.get(), "RBI is read at most once a day");

        mvc.perform(get("/api/admin/import/rbi").with(user("editor"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.withdrawnList.pageUrl").value(PAGE))
                .andExpect(jsonPath("$.withdrawnList.lastAttemptOn").value("2026-12-26"))
                .andExpect(jsonPath("$.withdrawnList.lastRun.sections['RRA 2.0'].added").value(4))
                .andExpect(jsonPath("$.withdrawnList.stored[*].section",
                        contains("Department of Regulation", "Department of Supervision", "RRA 2.0")))
                .andExpect(jsonPath("$.withdrawnList.stored[?(@.section == 'Department of Supervision')].rows", contains(5)));
        mvc.perform(get("/api/crosswalk").param("q", "RTGS operating hours")).andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[0].oldTitle").value("Real Time Gross Settlement (RTGS) System – Increase in operating hours"))
                .andExpect(jsonPath("$.rows[0].oldDepartment").value("Department of Payment and Settlement Systems"))
                .andExpect(jsonPath("$.rows[0].withdrawnListSection").value("RRA 2.0"));
    }

    @Test
    @Order(2)
    void laterReadsFollowRowsRbiMovedOrRemovedButHoldBackWhenTheReadLooksCut() throws Exception {
        List<WithdrawnCircular> supervision = WithdrawnListParser.parse(WithdrawnListParserTest.fixture(), PAGE).stream()
                .filter(r -> r.section() == SUPERVISION).toList();
        importer.store(supervision, PAGE, TODAY);
        long gold = listRowId("DoS.CO.PPG/SEC.13/11.01.005/2024-25");

        // RBI adds a row on top (so S No. 2 becomes 3) and takes the row with S No. 38 off its list.
        WithdrawnCircular moved = supervision.get(1);
        List<WithdrawnCircular> next = new ArrayList<>(List.of(supervision.get(0),
                new WithdrawnCircular(SUPERVISION, moved.serial() + 1, moved.refNo(), moved.title(), moved.date(), null, moved.url(), moved.linkId()),
                supervision.get(3), supervision.get(4)));
        var counts = importer.store(next, PAGE, TODAY.plusDays(1)).get(SUPERVISION);

        assertEquals(new WithdrawnListImporter.SectionCounts(4, 0, 1, 3, 1, 0, 0, false), counts);
        assertEquals(4, count("Department of Supervision"));
        assertEquals(gold, listRowId("DoS.CO.PPG/SEC.13/11.01.005/2024-25"), "a row that moved keeps its id");
        assertEquals(3, jdbc.queryForObject("select list_serial from circular_crosswalk where id = ?", Integer.class, gold));
        assertEquals(0, jdbc.queryForObject("select count(*) from circular_crosswalk where old_ref_no = 'DBS.CO/CSITE/5514/31.01.015/2018-19'", Integer.class));
        assertEquals(TODAY.plusDays(1), jdbc.queryForObject("select max(read_on) from circular_crosswalk where withdrawn_list_section = 'Department of Supervision'", LocalDate.class));

        var cut = importer.store(List.of(supervision.get(0)), PAGE, TODAY.plusDays(2)).get(SUPERVISION);
        assertTrue(cut.removalHeld());
        assertEquals(0, cut.removed());
        assertEquals(4, count("Department of Supervision"));
        assertEquals(1, jdbc.queryForObject("select count(*) from circular_crosswalk where source = 'editor'", Integer.class),
                "the editor's row with a list row's number is still there");
    }

    private long insert(String source, String refNo, String title, Long toDocument) {
        return jdbc.queryForObject("""
                insert into circular_crosswalk (old_ref_no, old_title, to_document_id, source, read_on)
                values (?, ?, ?, ?, ?) returning id""", Long.class, refNo, title, toDocument, source, TODAY);
    }

    private long listRowId(String refNo) {
        return jdbc.queryForObject("select id from circular_crosswalk where source = 'withdrawn_list' and old_ref_no = ?", Long.class, refNo);
    }

    private int count(String section) {
        return jdbc.queryForObject("select count(*) from circular_crosswalk where source = 'withdrawn_list' and withdrawn_list_section = ?",
                Integer.class, section);
    }
}
