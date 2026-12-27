package com.eqomply.rbisimplify.crosswalk;

import com.eqomply.rbisimplify.document.DocumentStatusService;
import com.eqomply.rbisimplify.ingest.rbi.RbiPageParser;
import com.eqomply.rbisimplify.returns.ReturnLinkBackfill;
import org.junit.jupiter.api.BeforeEach;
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
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * PR4 A5 and A6 on a fresh install (every migration, the seed pack and the start-up backfills) on 26 Dec 2026: RBI's
 * returns list and part of its withdrawn-circulars list as loaded by V44/V45, a Master Direction repeal list read from
 * stored RBI text, the duty links, and the two public endpoints.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class CrosswalkAndReturnsIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final LocalDate TODAY = LocalDate.of(2026, 12, 26);
    static final String NBFC = profile("NBFC");

    @TestConfiguration
    static class FixedDay {
        @Bean @Primary
        Clock fixedClock() {
            return Clock.fixed(TODAY.atTime(12, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant(), ZoneId.of("Asia/Kolkata"));
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired CrosswalkBackfill crosswalk;
    @Autowired ReturnLinkBackfill returnLinks;
    @Autowired DocumentStatusService statuses;

    /** A live, published NBFC seed document, given the KYC Direction's repeal appendix as its stored RBI text. */
    long kyc;

    @BeforeEach
    void storeTheKycRepealAppendixAsRbiText() throws IOException {
        kyc = jdbc.queryForObject("select id from document where code = 'kyc'", Long.class);
        if (jdbc.queryForObject("select count(*) from chapter where document_id = ? and code = 'APP'", Integer.class, kyc) > 0) return;
        RbiPageParser.Page page = RbiPageParser.parse(fixture("md-11566-repeal-appendix.html"),
                "https://www.rbi.org.in/Scripts/BS_ViewMasDirections.aspx?id=11566");
        Long chapter = jdbc.queryForObject("insert into chapter (document_id, code, name, sort_order) values (?, 'APP', 'Appendix', 99) returning id",
                Long.class, kyc);
        int order = 1000;
        for (RbiPageParser.Para p : page.chapters().stream().flatMap(c -> c.paragraphs().stream()).toList()) {
            jdbc.update("insert into paragraph (chapter_id, document_id, no, heading, body, sort_order) values (?, ?, ?, ?, ?, ?)",
                    chapter, kyc, "APP-" + p.no(), p.heading(), p.body(), order++);
        }
    }

    @Test
    void v44LoadsRbisWholeReturnsListWithNoDueDates() throws Exception {
        assertEquals(232, jdbc.queryForObject("select count(*) from rbi_return", Integer.class), "227 RBI rows, row 226 holding six returns");
        assertEquals(17, jdbc.queryForObject("select count(*) from rbi_return where entity_group = 'NBFC'", Integer.class));
        assertEquals("All NBFCs and ARCs", jdbc.queryForObject("select filer from rbi_return where code = 'DNBS10'", String.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from rbi_return where read_on <> date '2026-12-26'", Integer.class));

        mvc.perform(get("/api/returns")).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(232))
                .andExpect(jsonPath("$.entityType").doesNotExist())
                .andExpect(jsonPath("$.note").value("RBI's list gives no due dates. Where an editor has read one from RBI's text, it shows here; otherwise check the paragraph."))
                .andExpect(jsonPath("$.rows[0].sno").value("1"))
                .andExpect(jsonPath("$.rows[0].dueOn").doesNotExist())
                .andExpect(jsonPath("$.rows[231].sno").value("227"))
                .andExpect(jsonPath("$.sources[0].url").value("https://www.rbi.org.in/scripts/BS_Listofallreturns.aspx"))
                .andExpect(jsonPath("$.sources[0].readOn").value("2026-12-26"))
                .andExpect(jsonPath("$.sources[0].rows").value(232));
    }

    @Test
    void anNbfcSeesOnlyReturnsItsTypeFilesWithTheLiveDutiesThatNameThem() throws Exception {
        assertTrue(statuses.all().byId().get(kyc).live(), "the kyc seed document is live on the test day");
        jdbc.update("""
                insert into obligation (code, document_id, para, title, plain, source, sort_order, due_kind, review_state)
                values ('t-dnbs10', ?, '5', 'Let the auditor file the DNBS10 certificate on CIMS', null, 'ai', 900, 'recurring', 'unchecked')
                on conflict do nothing""", kyc);
        returnLinks.runNow();

        mvc.perform(get("/api/returns").param("profile", NBFC)).andExpect(status().isOk())
                .andExpect(jsonPath("$.entityType").value("NBFC"))
                .andExpect(jsonPath("$.rows[*].entityTypes", everyItem(hasItem("NBFC"))))
                .andExpect(jsonPath("$.rows[?(@.code == 'DNBS10')].duties[*].code", hasItem("t-dnbs10")))
                .andExpect(jsonPath("$.rows[?(@.code == 'DNBS10')].entityGroup", contains("NBFC")))
                .andExpect(jsonPath("$.rows[?(@.code == 'RAQ')]", empty()))
                .andExpect(jsonPath("$.linkedDuties", greaterThanOrEqualTo(1)));
        mvc.perform(get("/api/returns").param("profile", profile("UCB"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[?(@.code == 'DNBS10')]", empty()))
                .andExpect(jsonPath("$.rows[?(@.name == 'Return on Assets and Liabilities (RAL)')]", hasSize(1)));

        jdbc.update("update obligation set retired_at = now() where code = 't-dnbs10'");
        returnLinks.runNow();
        assertEquals(0, jdbc.queryForObject("select count(*) from obligation_return r join obligation o on o.id = r.obligation_id where o.code = 't-dnbs10'", Integer.class),
                "a retired duty loses its links on the next run");
    }

    @Test
    void v45LoadsTheReadPartOfRbisWithdrawnListAndTheSearchFindsItByNumberOrWords() throws Exception {
        assertEquals(140, jdbc.queryForObject("select count(*) from circular_crosswalk where source = 'withdrawn_list'", Integer.class));

        mvc.perform(get("/api/crosswalk").param("q", "dor.cre.rec.402/07-01-001")).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.rows[0].oldRefNo").value("DOR.CRE.REC.402/07-01-001/2025-26"))
                .andExpect(jsonPath("$.rows[0].oldDate").value("2026-02-13"))
                .andExpect(jsonPath("$.rows[0].sourceLabel").value("On RBI's list of withdrawn circulars"))
                .andExpect(jsonPath("$.rows[0].onWithdrawnList").value(true))
                .andExpect(jsonPath("$.rows[0].withdrawnListSection").value("Department of Regulation"))
                .andExpect(jsonPath("$.rows[0].to").doesNotExist());
        mvc.perform(get("/api/crosswalk").param("q", "Master Circular Housing Finance")).andExpect(status().isOk())
                .andExpect(jsonPath("$.total", greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.rows[*].oldTitle", hasItem("Master Circular - Housing Finance")));
        mvc.perform(get("/api/crosswalk")).andExpect(status().isOk())
                .andExpect(jsonPath("$.rows", empty()))
                .andExpect(jsonPath("$.sources[*].source", contains("md_annex", "withdrawn_list", "editor")))
                .andExpect(jsonPath("$.sources[1].rows").value(140))
                .andExpect(jsonPath("$.sources[1].url").value("https://www.rbi.org.in/Scripts/NotificationUserWithdrawnCircular.aspx"));
        mvc.perform(get("/api/crosswalk").param("q", "kyc").param("limit", "0")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("limit must be from 1 to 200."));
    }

    @Test
    void aRepealListInStoredRbiTextPointsItsCircularsAtTheDirectionAndIsReadAgainSafely() throws Exception {
        CrosswalkBackfill.Report first = crosswalk.runNow();
        assertEquals(7, first.rows());
        crosswalk.runNow();
        assertEquals(7, jdbc.queryForObject("select count(*) from circular_crosswalk where source = 'md_annex' and to_document_id = ?", Integer.class, kyc),
                "a second run replaces the rows, it does not add to them");

        jdbc.update("""
                insert into circular_crosswalk (old_ref_no, old_title, old_date, withdrawn_list_section, source, source_url, read_on)
                values ('DBOD.BP.BC.92/C.469-76', 'A circular on the list', date '1976-08-12', 'Department of Regulation', 'withdrawn_list',
                        'https://www.rbi.org.in/Scripts/NotificationUserWithdrawnCircular.aspx', date '2026-12-26')""");
        mvc.perform(get("/api/crosswalk").param("q", "DBOD.BP.BC.92/C.469-76")).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.rows[0].source").value("md_annex"))
                .andExpect(jsonPath("$.rows[0].sourceLabel").value("RBI text"))
                .andExpect(jsonPath("$.rows[0].oldDate").value("1976-08-12"))
                .andExpect(jsonPath("$.rows[0].to.code").value("kyc"))
                .andExpect(jsonPath("$.rows[0].to.live").value(true))
                .andExpect(jsonPath("$.rows[0].to.statusKind").exists())
                .andExpect(jsonPath("$.rows[0].onWithdrawnList").value(true))
                .andExpect(jsonPath("$.rows[0].withdrawnListSection").value("Department of Regulation"));
        jdbc.update("delete from circular_crosswalk where old_title = 'A circular on the list'");

        jdbc.update("delete from paragraph where document_id = ? and no like 'APP-%'", kyc);
        jdbc.update("delete from chapter where document_id = ? and code = 'APP'", kyc);
        crosswalk.runNow();
        assertEquals(0, jdbc.queryForObject("select count(*) from circular_crosswalk where source = 'md_annex' and to_document_id = ?", Integer.class, kyc),
                "a list that left RBI's text leaves the crosswalk");
        assertEquals(140, jdbc.queryForObject("select count(*) from circular_crosswalk where source = 'withdrawn_list'", Integer.class),
                "RBI's withdrawn-list rows are never touched by the backfill");
    }

    private static String profile(String type) {
        return "{\"entityType\":\"" + type + "\"}";
    }

    private static String fixture(String name) throws IOException {
        try (InputStream in = CrosswalkAndReturnsIntegrationTest.class.getResourceAsStream("/rbi/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
