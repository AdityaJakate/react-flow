package com.eqomply.rbisimplify.bridge;

import com.eqomply.rbisimplify.export.IcsReader;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * PR5 part A on a fresh install (every migration and the seed pack) on 26 Dec 2026: the reader as on a chosen date,
 * editor-checked due dates on returns and their calendar, and the penalties page with verified statutory sections.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only",
        "app.public-base-url=https://rbi.example.com/"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class BridgeIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final LocalDate TODAY = LocalDate.of(2026, 12, 26);
    static final String NBFC = "{\"entityType\":\"NBFC\"}";

    @TestConfiguration
    static class Fixtures {
        @Bean @Primary
        Clock fixedClock() {
            return Clock.fixed(TODAY.atTime(12, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant(), ZoneId.of("Asia/Kolkata"));
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;

    JsonNode getJson(MockHttpServletRequestBuilder req) throws Exception {
        return json.readTree(mvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    // ---------- A7 as-on-date ----------

    /** rbc is changed by rbcA2 and rbcA3 (seed links); the dates are set here so the split is known. */
    void datesForRbc() {
        jdbc.update("update document set effective_on = '2026-07-01' where code = 'rbcA2'");
        jdbc.update("update document set effective_on = '2027-01-01' where code = 'rbcA3'");
        jdbc.update("update document set effective_on = '2025-11-28' where code = 'rbc'");
        jdbc.update("update paragraph set effective_from = '2027-01-01' where no = '100D' and document_id = (select id from document where code = 'rbc')");
    }

    static List<String> codes(JsonNode links) {
        List<String> out = new ArrayList<>();
        links.forEach(l -> out.add(l.get("code").asText()));
        return out;
    }

    static JsonNode paragraph(JsonNode detail, String no) {
        for (JsonNode c : detail.get("chapters")) for (JsonNode p : c.get("paragraphs")) if (no.equals(p.get("no").asText())) return p;
        throw new AssertionError("no paragraph " + no);
    }

    @Test
    void theReaderIsWorkedOutAsOnTheChosenDayFromTheDatesWeHold() throws Exception {
        datesForRbc();
        JsonNode today = getJson(get("/api/documents/rbc"));
        assertEquals("2026-12-26", today.at("/asOn/date").asText());
        assertTrue(today.at("/asOn/isToday").asBoolean());
        assertEquals("Worked out from the dates we hold; it is not a record of what this site showed on that date.",
                today.at("/asOn/note").asText());
        assertTrue(codes(today.at("/asOn/amendmentsInForce")).contains("rbcA2"));
        assertFalse(codes(today.at("/asOn/amendmentsInForce")).contains("rbcA3"));
        assertTrue(codes(today.at("/asOn/amendmentsNotYet")).contains("rbcA3"));
        assertFalse(paragraph(today, "100D").get("inForceOnDate").asBoolean());
        assertEquals("2027-01-01", paragraph(today, "100D").get("inForceFrom").asText());
        assertTrue(paragraph(today, "22").get("inForceOnDate").asBoolean());
        assertEquals("2025-11-28", paragraph(today, "22").get("inForceFrom").asText());

        JsonNode march = getJson(get("/api/documents/rbc").param("asOn", "2026-03-31"));
        JsonNode inserted = paragraph(march, "101A");
        assertEquals("Inserted", inserted.at("/notices/0/kind").asText(), "seed: rbcA2 inserts 101A");
        assertEquals("2026-07-01", inserted.get("inForceFrom").asText(), "an inserted paragraph starts with the amendment");
        assertFalse(inserted.get("inForceOnDate").asBoolean());
        assertTrue(paragraph(today, "101A").get("inForceOnDate").asBoolean());
        assertFalse(march.at("/asOn/isToday").asBoolean());
        assertTrue(codes(march.at("/asOn/amendmentsNotYet")).containsAll(List.of("rbcA2", "rbcA3")));
        assertEquals(List.of("rbcA2", "rbcA3"), codes(march.at("/asOn/amendmentsNotYet")).stream()
                .filter(c -> c.startsWith("rbcA")).toList(), "soonest first");
        for (JsonNode l : march.get("links"))
            if (l.get("code").asText().equals("rbcA2")) {
                assertEquals("2026-07-01", l.get("effectiveOn").asText());
                assertEquals("IN_FORCE_FROM", l.get("statusKind").asText(), "the link's status as on 31 Mar 2026");
            }

        JsonNode january = getJson(get("/api/documents/rbc").param("asOn", "2027-01-02"));
        assertTrue(codes(january.at("/asOn/amendmentsInForce")).containsAll(List.of("rbcA2", "rbcA3")));
        assertEquals(List.of(), codes(january.at("/asOn/amendmentsNotYet")).stream().filter(c -> c.startsWith("rbcA")).toList());
        assertTrue(paragraph(january, "100D").get("inForceOnDate").asBoolean());
        assertEquals("AMENDED", january.at("/document/statusKind").asText());

        JsonNode beforeItStarted = getJson(get("/api/documents/rbc").param("asOn", "2025-01-01"));
        assertEquals("IN_FORCE_FROM", beforeItStarted.at("/document/statusKind").asText());
        assertFalse(paragraph(beforeItStarted, "22").get("inForceOnDate").asBoolean());

        // every notice says whether it was in force on the day, from its own date
        for (String day : List.of("2026-03-31", "2027-01-02"))
            for (JsonNode c : getJson(get("/api/documents/rbc").param("asOn", day)).get("chapters"))
                for (JsonNode p : c.get("paragraphs"))
                    for (JsonNode n : p.path("notices")) {
                        boolean expected = n.has("effectiveOn") && !LocalDate.parse(n.get("effectiveOn").asText()).isAfter(LocalDate.parse(day));
                        assertEquals(expected, n.get("inForceOnDate").asBoolean(), day + " " + n);
                    }

        mvc.perform(get("/api/documents/rbc").param("asOn", "31/03/2026"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("asOn must be a date such as 2026-03-31."));
    }

    @Test
    void penaltyNotesInTheReaderSayWhetherTheyOnlyNameTheSectionsTheTextIsIssuedUnder() throws Exception {
        jdbc.update("""
                update document set ai_penalties = '[{"text": "These directions are issued under Section 35A of the Banking Regulation Act, 1949, so failing to follow them can lead to action by RBI under that Act.", "paras": ["Preamble"]},
                  {"text": "Delay in closing a card costs Rs 500 a day.", "paras": ["19"]}]'::jsonb where code = 'kyc'""");
        JsonNode kyc = getJson(get("/api/documents/kyc"));
        assertEquals("direction_power", kyc.at("/penaltyNotes/0/kind").asText());
        assertEquals("consequence", kyc.at("/penaltyNotes/1/kind").asText());

        JsonNode p1 = null;
        for (JsonNode r : getJson(get("/api/penalties")).get("rows")) if (r.get("code").asText().equals("p1")) p1 = r;
        assertNotNull(p1);
        assertEquals(1, p1.get("textSays").size(), "only the note naming the direction-making section");
        assertTrue(p1.at("/textSays/0/text").asText().startsWith("These directions are issued under Section 35A"));
    }

    // ---------- U10 penalties ----------

    @Test
    void thePenaltiesPageGivesOurMappingTheSampleSizeAndOnlyVerifiedSections() throws Exception {
        assertEquals(5, jdbc.queryForObject("select count(*) from penalty_power where checked", Integer.class));
        jdbc.update("""
                insert into penalty_power (entity_group, act, section, label, source_url, read_on, checked, evidence)
                values ('RRB', 'Banking Regulation Act, 1949', 'Section 47A(1)(c) read with Sections 46(4)(i) and 51(1)',
                        'Not read yet', 'https://example.com', '2026-12-26', false, 'from memory')""");

        JsonNode all = getJson(get("/api/penalties"));
        assertEquals(8, all.get("total").asInt());
        assertEquals(8, all.get("shown").asInt());
        assertEquals("8 penalties loaded; too few to read a trend", all.get("sampleNote").asText());
        assertTrue(all.get("tooFewForTrend").asBoolean());
        assertEquals(0, all.get("powers").size());
        Map<String, JsonNode> groups = new LinkedHashMap<>();
        all.get("groups").forEach(g -> groups.put(g.get("code").asText(), g));
        assertEquals(List.of("BANK", "COOP_BANK", "RRB", "NBFC", "HFC", "PSO", "OTHER"), new ArrayList<>(groups.keySet()));
        assertEquals(8, groups.get("NBFC").get("count").asInt(), "every loaded penalty is on a finance company");
        assertEquals(0, groups.get("RRB").get("powers").size(), "an unchecked section is never shown");
        assertEquals("Section 47A(1)(c) read with Section 46(4)(i)", groups.get("BANK").at("/powers/0/section").asText());
        assertEquals("Section 52A", groups.get("HFC").at("/powers/0/section").asText());
        assertEquals("Section 30", groups.get("PSO").at("/powers/0/section").asText());

        JsonNode nbfcs = getJson(get("/api/penalties").param("entityGroup", "NBFC"));
        assertEquals("8 penalties loaded for NBFCs; too few to read a trend", nbfcs.get("sampleNote").asText());
        assertEquals("Section 58G(1)(b) read with Section 58B(5)(aa)", nbfcs.at("/powers/0/section").asText());
        assertEquals("Reserve Bank of India Act, 1934", nbfcs.at("/powers/0/act").asText());
        assertEquals("https://rbi.org.in/Scripts/PublicationsView.aspx?id=6449", nbfcs.at("/powers/0/sourceUrl").asText());
        assertEquals("2026-12-26", nbfcs.at("/powers/0/readOn").asText());

        JsonNode kyc = getJson(get("/api/penalties").param("entityGroup", "NBFC").param("theme", "doc:kyc"));
        assertEquals(Set.of("p1", "p3", "p4", "p6"), codesOf(kyc.get("rows")));
        for (JsonNode r : kyc.get("rows")) {
            assertEquals("NBFC", r.get("entityGroup").asText());
            assertEquals("doc:kyc", r.at("/themes/0/key").asText());
            assertEquals(r.hasNonNull("para"), r.has("paraTag"), "the paragraph is labelled our mapping when there is one");
        }
        assertEquals(0, getJson(get("/api/penalties").param("entityGroup", "BANK")).get("shown").asInt());
        mvc.perform(get("/api/penalties").param("entityGroup", "banks"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("entityGroup must be one of: BANK, COOP_BANK, RRB, NBFC, HFC, PSO, OTHER."));
        assertTrue(all.get("mappingNote").asText().startsWith("Entity type and theme are our mapping"));
    }

    static Set<String> codesOf(JsonNode rows) {
        Set<String> out = new HashSet<>();
        rows.forEach(r -> out.add(r.get("code").asText()));
        return out;
    }

    // ---------- A6 part 2 returns ----------

    @Test
    void anEditorChecksWhenAReturnIsDueAndOnlyThenItShowsAndGoesInTheCalendar() throws Exception {
        JsonNode list = getJson(get("/api/returns").param("profile", NBFC));
        assertEquals(0, list.get("checked").asInt());
        JsonNode first = list.at("/rows/0");
        long id = first.get("id").asLong();
        assertFalse(first.has("due"), "not checked: the page says Check the paragraph");

        String quarterly = "{\"dueText\": \"Quarterly, by the 15th of the month after each quarter\", \"documentCode\": \"rbc\", \"para\": \"22\"}";
        mvc.perform(put("/api/admin/returns/" + id + "/due").contentType(MediaType.APPLICATION_JSON).content(quarterly).with(csrf()))
                .andExpect(status().is4xxClientError());
        mvc.perform(put("/api/admin/returns/" + id + "/due").contentType(MediaType.APPLICATION_JSON).content(quarterly).with(user("editor")))
                .andExpect(status().isForbidden());
        badRequest(id, "{\"dueText\": \" \", \"documentCode\": \"rbc\", \"para\": \"22\"}", "Due wording is required.");
        badRequest(id, "{\"dueText\": \"Monthly, by the 7th\", \"documentCode\": \"nothing\", \"para\": \"22\"}", "Document nothing is not in the library.");
        badRequest(id, "{\"dueText\": \"Monthly, by the 7th\", \"documentCode\": \"rbc\", \"para\": \"999\"}", "Paragraph 999 is not in rbc's stored text.");
        badRequest(id, "{\"dueText\": \"As RBI may specify\", \"documentCode\": \"rbc\", \"para\": \"22\"}",
                "We couldn't read when it is due from these words. Use RBI's wording, such as 'within 15 days from the end of each quarter'.");
        mvc.perform(put("/api/admin/returns/999999/due").contentType(MediaType.APPLICATION_JSON).content(quarterly).with(user("editor")).with(csrf()))
                .andExpect(status().isNotFound());

        JsonNode row = json.readTree(mvc.perform(put("/api/admin/returns/" + id + "/due").contentType(MediaType.APPLICATION_JSON)
                .content(quarterly).with(user("editor")).with(csrf())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode due = row.get("due");
        assertEquals("recurring", due.get("kind").asText());
        assertEquals("quarterly", due.get("frequency").asText());
        assertEquals("Quarterly, by the 15th of the month after each quarter", due.get("text").asText());
        assertEquals("22", due.get("para").asText());
        assertEquals("rbc", due.get("documentCode").asText());
        assertEquals("2027-01-15", due.get("nextDueOn").asText());
        assertTrue(due.get("words").asText().startsWith("Every quarter"), due.get("words").asText());
        assertTrue(due.get("inCalendar").asBoolean());
        assertFalse(due.has("wordingInText"), "paragraph 22 is stored as an editor's summary: no RBI text to compare with");
        jdbc.update("update paragraph set body = 'The return shall be submitted Quarterly, by the 15th of the month after each quarter.' "
                + "where no = '7' and document_id = (select id from document where code = 'rbc')");
        JsonNode inText = json.readTree(mvc.perform(put("/api/admin/returns/" + id + "/due").contentType(MediaType.APPLICATION_JSON)
                .content(quarterly.replace("\"22\"", "\"7\"")).with(user("editor")).with(csrf())).andReturn().getResponse().getContentAsString());
        assertTrue(inText.at("/due/wordingInText").asBoolean(), "the wording is the paragraph's own words");
        mvc.perform(put("/api/admin/returns/" + id + "/due").contentType(MediaType.APPLICATION_JSON).content(quarterly)
                .with(user("editor")).with(csrf())).andExpect(status().isOk());
        assertEquals("editor", due.get("checkedBy").asText());
        assertEquals(3, jdbc.queryForObject("select count(*) from audit_log where action = 'return_due' and entity_id = ?", Integer.class,
                String.valueOf(id)));

        JsonNode after = getJson(get("/api/returns").param("profile", NBFC));
        assertEquals(1, after.get("checked").asInt());
        assertEquals("quarterly", after.at("/rows/0/due/frequency").asText());

        String ics = mvc.perform(get("/api/export/returns.ics").param("profile", NBFC))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/calendar;charset=UTF-8"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"rbi-returns.ics\""))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        IcsReader.Calendar cal = IcsReader.read(ics);
        assertEquals(1, cal.events().size());
        Map<String, String> ev = cal.events().get(0);
        assertEquals("FREQ=MONTHLY;BYMONTH=1,4,7,10;BYMONTHDAY=15", ev.get("RRULE"));
        assertEquals("20270115", ev.get("DTSTART;VALUE=DATE"));
        assertEquals("https://rbi.example.com/documents/rbc", ev.get("URL"));
        assertTrue(ev.get("DESCRIPTION").contains("Checked by editor on 26 Dec 2026."), ev.get("DESCRIPTION"));

        mvc.perform(delete("/api/admin/returns/" + id + "/due").with(user("editor")).with(csrf())).andExpect(status().isNoContent());
        assertFalse(getJson(get("/api/returns").param("profile", NBFC)).at("/rows/0").has("due"));
        assertEquals(0, IcsReader.read(mvc.perform(get("/api/export/returns.ics")).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8)).events().size(), "an empty calendar is still a calendar");
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_log where action = 'return_due_cleared'", Integer.class));
    }

    void badRequest(long id, String body, String message) throws Exception {
        mvc.perform(put("/api/admin/returns/" + id + "/due").contentType(MediaType.APPLICATION_JSON).content(body).with(user("editor")).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(message));
    }
}
