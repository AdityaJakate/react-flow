package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.digest.DigestJob;
import com.eqomply.rbisimplify.digest.DigestMailer;
import com.eqomply.rbisimplify.digest.FakeMailSender;
import com.eqomply.rbisimplify.export.CsvWriter;
import com.eqomply.rbisimplify.obligation.GateState;
import com.eqomply.rbisimplify.obligation.TrustGate;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * PR4a on a fresh install (every migration and the seed pack) on 26 Dec 2026: register exports, the weekly email with
 * a fake mail sender, who a duty covers, review coverage and targets, Report an error and the editor review queue.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only",
        "app.digest.enabled=true", "app.public-base-url=https://rbi.example.com/", "app.mail.from=weekly@rbi.example.com"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class HabitIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final LocalDate TODAY = LocalDate.of(2026, 12, 26);
    static final String NBFC = "{\"entityType\":\"NBFC\",\"layer\":\"Middle Layer\",\"nbfcType\":\"ICC\"}";

    @TestConfiguration
    static class Fixtures {
        @Bean @Primary
        Clock fixedClock() {
            return Clock.fixed(TODAY.atTime(12, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant(), ZoneId.of("Asia/Kolkata"));
        }

        @Bean
        JavaMailSender fakeMail() { return new FakeMailSender(); }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JavaMailSender mail;
    @Autowired DigestJob job;
    @Autowired DigestMailer mailer;
    @Autowired ObjectMapper json;
    @MockitoSpyBean TrustGate gate;

    FakeMailSender fake() { return (FakeMailSender) mail; }

    /** What was sent, once the background sign-up emails queued so far are done. */
    List<MimeMessage> sent() {
        assertTrue(mailer.awaitIdle(java.time.Duration.ofSeconds(10)), "background mail done");
        return fake().drain();
    }

    @BeforeEach
    void clean() {
        sent();
        fake().fail = false;
        reset(gate);
    }

    static String q(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    // ---------- A3 export ----------

    @Test
    void theCsvHoldsTheSameRegisterAsTheViewWithoutUncheckedAiByDefault() throws Exception {
        JsonNode view = json.readTree(mvc.perform(get("/api/view").param("profile", NBFC)).andReturn().getResponse().getContentAsString());
        int all = view.get("obligations").size();
        int unchecked = 0;
        for (JsonNode o : view.get("obligations")) if ("AI_UNCHECKED".equals(o.path("sourceTag").path("kind").asText())) unchecked++;
        assertTrue(all > 0);

        MvcResult r = mvc.perform(get("/api/export/register.csv").param("profile", NBFC).param("scope", "mine"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/csv;charset=UTF-8"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"rbi-simplify-register-2026-12-26.csv\""))
                .andReturn();
        String csv = new String(r.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        List<String> records = records(csv);
        assertEquals(unchecked == 0 ? "No lines left out." : String.format(java.util.Locale.ENGLISH, "%,d", unchecked) + (unchecked == 1 ? " line" : " lines")
                + " left out: AI drafts that no automatic check has passed.", unquote(records.get(0)), "the first line says what was left out and why");
        assertEquals("Obligation ID,Duty,Plain words,Duty type,Who,Due,Due date,Frequency,Effective from,"
                + "Document,Ref no,Para,Document status,Label,RBI link", records.get(1));
        int footer = 4; // empty row + three lines
        int head = 2; // the left-out line and the column header
        assertEquals(all - unchecked, records.size() - head - footer, "the register without AI drafts, between the header and the footer");
        assertTrue(unquote(records.get(records.size() - 3)).startsWith("Independent site, not affiliated with RBI."));
        assertTrue(unquote(records.get(records.size() - 2)).startsWith("This register is still being checked: ")
                || unquote(records.get(records.size() - 2)).equals(GateState.MET_LINE));
        assertTrue(unquote(records.get(records.size() - 1)).startsWith("Exported on 26 Dec 2026 for Non-banking financial company (NBFC)."), records.get(records.size() - 1));
        assertFalse(csv.contains(",AI draft · not checked,"), "no AI draft row");

        String withAi = mvc.perform(get("/api/export/register.csv").param("profile", NBFC).param("includeUncheckedAi", "true"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals(records(csv).size(), records(withAi).size(), "includeUncheckedAi is ignored: AI drafts never leave the app");
        assertFalse(withAi.contains(",AI draft · not checked,"), "no AI draft row, even when asked for");

        mvc.perform(get("/api/export/register.csv").param("scope", "mine")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Choose your entity type first, or use scope=all."));
        mvc.perform(get("/api/export/register.csv").param("scope", "mine").param("profile", "{\"entityType\":\"XYZ\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/export/register.csv")).andExpect(status().isOk()); // all, no profile
    }

    static String unquote(String cell) {
        return cell.startsWith("\"") && cell.endsWith("\"") ? cell.substring(1, cell.length() - 1).replace("\"\"", "\"") : cell;
    }

    /** CSV records (rows may hold quoted line breaks), first cell only for footers, whole line otherwise. */
    static List<String> records(String csv) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        String body = csv.startsWith(CsvWriter.BOM) ? csv.substring(1) : csv;
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c == '"') quoted = !quoted;
            if (!quoted && c == '\r' && i + 1 < body.length() && body.charAt(i + 1) == '\n') {
                out.add(cur.toString());
                cur.setLength(0);
                i++;
            } else cur.append(c);
        }
        return out;
    }

    @Test
    void theCalendarParsesBackWithFutureDatesAndUniqueUids() throws Exception {
        String ics = mvc.perform(get("/api/export/calendar.ics").param("scope", "all").param("includeUncheckedAi", "true"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/calendar;charset=UTF-8"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        var cal = com.eqomply.rbisimplify.export.IcsReader.read(ics);
        assertFalse(cal.events().isEmpty(), "the seed has dates after today");
        Set<String> uids = new HashSet<>();
        for (Map<String, String> e : cal.events()) {
            assertTrue(uids.add(e.get("UID")), "unique " + e.get("UID"));
            assertTrue(e.get("UID").endsWith("@rbi-simplify"));
            assertFalse(LocalDate.parse(e.get("DTSTART;VALUE=DATE"), java.time.format.DateTimeFormatter.BASIC_ISO_DATE).isBefore(TODAY));
            assertTrue(e.get("URL").startsWith("https://rbi.example.com/documents/"));
            assertTrue(e.get("DESCRIPTION").contains("Independent site, not affiliated with RBI."));
        }
    }

    // ---------- A4 weekly email ----------

    @Test
    void signUpConfirmSendAndStopWithTheFakeMailSender() throws Exception {
        jdbc.update("delete from digest_subscription");
        mvc.perform(get("/api/digest")).andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.gate.met").isBoolean()).andExpect(jsonPath("$.gate.line").isString())
                .andExpect(jsonPath("$.gate.reasons").isArray());
        mvc.perform(subscribe("not-an-address", NBFC)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Enter an email address such as name@example.com."));
        mvc.perform(subscribe("asha@example.com", "{\"layer\":\"Base Layer\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/digest/subscribe").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"asha@example.com\",\"profile\":" + NBFC + "}")).andExpect(status().isForbidden()); // no CSRF

        mvc.perform(post("/api/digest/subscribe").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"Asha@Example.com\",\"profile\":" + NBFC + ",\"termsVersion\":\"2026-12-28\"}"))
                .andExpect(status().isAccepted());
        assertEquals("2026-12-28", jdbc.queryForObject("select terms_version from digest_subscription", String.class),
                "the terms version the reader saw is kept");
        List<MimeMessage> confirm = sent();
        assertEquals(1, confirm.size());
        assertEquals("Confirm your weekly RBI Simplify email", confirm.get(0).getSubject());
        assertEquals("weekly@rbi.example.com", confirm.get(0).getFrom()[0].toString());
        String text = text(confirm.get(0));
        Matcher m = Pattern.compile("https://rbi\\.example\\.com/digest/confirm\\?token=([A-Za-z0-9_-]{43})").matcher(text);
        assertTrue(m.find(), text);
        String token = m.group(1);
        assertEquals("pending", stateOf("asha@example.com"));
        assertEquals(1, jdbc.queryForObject("select count(*) from digest_subscription", Integer.class), "one row only");

        mvc.perform(subscribe("asha@example.com", NBFC)).andExpect(status().isAccepted());
        assertTrue(sent().isEmpty(), "a second sign-up within 10 minutes sends nothing, and says nothing");

        // A mail scanner opening the link (or an old email's API link) changes nothing: it lands on the confirm page.
        mvc.perform(get("/api/digest/confirm").param("token", token))
                .andExpect(status().isSeeOther()).andExpect(header().string("Location", "/digest/confirm?token=" + token));
        mvc.perform(get("/api/digest/confirm").param("token", "not a token"))
                .andExpect(status().isSeeOther()).andExpect(header().string("Location", "/digest/confirm"));
        assertEquals("pending", stateOf("asha@example.com"), "a GET confirms nothing");

        // The page's Confirm button.
        mvc.perform(post("/api/digest/confirm").param("token", token)).andExpect(status().isForbidden()); // no CSRF
        mvc.perform(post("/api/digest/confirm").with(csrf()).param("token", "x".repeat(43)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("invalid"));
        mvc.perform(post("/api/digest/confirm").with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("invalid"));
        mvc.perform(post("/api/digest/confirm").with(csrf()).param("token", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("confirmed"));
        mvc.perform(post("/api/digest/confirm").with(csrf()).param("token", token)).andExpect(jsonPath("$.status").value("confirmed"));
        assertEquals("active", stateOf("asha@example.com"));

        // Gate not met (the seed is mostly undated): nothing is sent, and the admin says why.
        doReturn(new GateState(false, List.of("55.7% of duties have no due date yet (target under 5%)."),
                "This register is still being checked: 55.7% of duties have no due date yet.")).when(gate).state();
        DigestJob.RunReport held = job.runNow();
        assertEquals("gate_unmet", held.outcome());
        assertEquals(0, held.sent());
        assertTrue(sent().isEmpty());
        mvc.perform(get("/api/admin/digest").with(user("editor")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.counts.active").value(1))
                .andExpect(jsonPath("$.lastRun.outcome").value("gate_unmet"))
                .andExpect(jsonPath("$.lastRun.reason").value(startsWith("This register is still being checked")))
                .andExpect(jsonPath("$.gate.met").value(false))
                .andExpect(jsonPath("$.missing").isEmpty());

        // Gate met, changes since the reader confirmed: one email with one-click stop.
        doReturn(new GateState(true, List.of(), GateState.MET_LINE)).when(gate).state();
        jdbc.update("update digest_subscription set confirmed_at = '2026-01-01T00:00:00Z'");
        DigestJob.RunReport ran = job.runNow();
        assertEquals("sent", ran.outcome());
        assertEquals(1, ran.sent());
        List<MimeMessage> weekly = sent();
        assertEquals(1, weekly.size());
        MimeMessage w = weekly.get(0);
        assertEquals("Asha@example.com", w.getAllRecipients()[0].toString(), "the part before the @ as typed");
        assertTrue(w.getSubject().startsWith("RBI Simplify weekly for Non-banking financial company (NBFC): "), w.getSubject());
        String unsubscribe = w.getHeader("List-Unsubscribe")[0];
        assertTrue(unsubscribe.matches("<https://rbi\\.example\\.com/api/digest/unsubscribe\\?token=[A-Za-z0-9_-]{43}>"), unsubscribe);
        assertEquals("List-Unsubscribe=One-Click", w.getHeader("List-Unsubscribe-Post")[0]);
        String body = text(w);
        assertTrue(body.contains("What changed since your last email"));
        assertTrue(body.contains("Independent site, not affiliated with RBI."));
        assertTrue(Pattern.compile("Stop these emails: https://rbi\\.example\\.com/digest/stop\\?token=[A-Za-z0-9_-]{43}").matcher(body).find(), body);
        assertFalse(body.contains("/api/digest/"), "readers' links open the site's pages");
        assertNotNull(jdbc.queryForObject("select last_sent_at from digest_subscription", Object.class));

        // Nothing changed and no duty came into the 30-day window since: no email.
        DigestJob.RunReport again = job.runNow();
        assertEquals(0, again.sent());
        assertEquals(1, again.nothingNew());
        assertTrue(sent().isEmpty());

        // Opening the stop address (a scanner, or a browser) only lands on the stop page.
        String unsubToken = unsubscribe.substring(unsubscribe.indexOf("token=") + 6, unsubscribe.length() - 1);
        mvc.perform(get("/api/digest/unsubscribe").param("token", unsubToken))
                .andExpect(status().isSeeOther()).andExpect(header().string("Location", "/digest/stop?token=" + unsubToken));
        mvc.perform(get("/api/digest/unsubscribe").param("token", "nope"))
                .andExpect(header().string("Location", "/digest/stop"));
        assertEquals("active", stateOf("asha@example.com"), "a GET stops nothing");

        // One click, as a mail app does it (and the stop page's button): a POST without cookies or CSRF.
        mvc.perform(post("/api/digest/unsubscribe").param("token", unsubToken).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .content("List-Unsubscribe=One-Click")).andExpect(status().isOk());
        assertEquals("unsubscribed", stateOf("asha@example.com"));
        mvc.perform(post("/api/digest/unsubscribe").param("token", "nope")).andExpect(status().isOk());

        // The next run deletes the stopped row and old pending ones.
        jdbc.update("insert into digest_subscription (email, profile, confirm_token, unsubscribe_token, status, created_at) "
                + "values ('old@example.com', '{\"entityType\":\"NBFC\"}', 'c-old', 'u-old', 'pending', '2026-12-01T00:00:00Z')");
        DigestJob.RunReport cleaned = job.runNow();
        assertEquals(1, cleaned.pendingDeleted());
        assertEquals(1, cleaned.unsubscribedDeleted());
        assertEquals(0, jdbc.queryForObject("select count(*) from digest_subscription", Integer.class));
    }

    @Test
    void aMailServerFailureIsCountedAndTheReaderToldNothing() throws Exception {
        jdbc.update("delete from digest_subscription");
        fake().fail = true;
        mvc.perform(subscribe("ravi@example.com", NBFC)).andExpect(status().isAccepted());
        assertEquals("pending", stateOf("ravi@example.com"));
        jdbc.update("update digest_subscription set status = 'active', confirmed_at = '2026-01-01T00:00:00Z'");
        doReturn(new GateState(true, List.of(), GateState.MET_LINE)).when(gate).state();
        DigestJob.RunReport r = job.runNow();
        assertEquals(1, r.failed());
        assertNull(jdbc.queryForObject("select last_sent_at from digest_subscription", Object.class), "tried again next week");
        jdbc.update("delete from digest_subscription");
    }

    private org.springframework.test.web.servlet.RequestBuilder subscribe(String email, String profile) {
        return post("/api/digest/subscribe").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"profile\":" + profile + "}");
    }

    private String stateOf(String email) {
        return jdbc.queryForObject("select status from digest_subscription where lower(email) = lower(?)", String.class, email);
    }

    static String text(Part p) throws Exception {
        if (p.isMimeType("text/plain")) return (String) p.getContent();
        if (p.getContent() instanceof Multipart mp) {
            for (int i = 0; i < mp.getCount(); i++) {
                BodyPart b = mp.getBodyPart(i);
                String t = text(b);
                if (t != null) return t;
            }
        }
        return null;
    }

    // ---------- A11 who a duty covers ----------

    @Test
    void anEditorSetsWhoADutyCoversAndTheViewSaysSo() throws Exception {
        JsonNode view = json.readTree(mvc.perform(get("/api/view")).andReturn().getResponse().getContentAsString());
        String code = null;
        for (JsonNode o : view.get("obligations")) if ("editor".equals(o.path("source").asText())) { code = o.get("code").asText(); break; }
        assertNotNull(code);
        mvc.perform(get("/api/view")).andExpect(jsonPath("$.obligations[?(@.code == '" + code + "')].applicabilityFrom").value("inherited"));
        mvc.perform(applicability(code, "{\"rule\": {\"attr\": \"layer\"}}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(containsString("needs is, in, notIn or has")));
        mvc.perform(put("/api/admin/obligations/" + code + "/applicability").contentType(MediaType.APPLICATION_JSON)
                .content("{\"rule\": null}").with(user("editor"))).andExpect(status().isForbidden()); // no CSRF
        mvc.perform(applicability("nope", "{\"rule\": null}")).andExpect(status().isNotFound());

        mvc.perform(applicability(code, "{\"rule\": {\"attr\": \"layer\", \"in\": [\"Middle Layer\", \"Upper Layer\"]}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.applicabilityFrom").value("editor"))
                .andExpect(jsonPath("$.applicability.in[1]").value("Upper Layer"));
        mvc.perform(get("/api/view")).andExpect(jsonPath("$.obligations[?(@.code == '" + code + "')].applicabilityFrom").value("editor"));
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_log where action = 'applicability' and entity_id = ?", Integer.class, code));
        assertEquals(1, jdbc.queryForObject("select count(*) from obligation_change c join obligation o on o.id = c.obligation_id "
                + "where o.code = ? and c.kind = 'changed' and c.detail -> 'fields' -> 'applicability' is not null", Integer.class, code));
        mvc.perform(applicability(code, "{\"rule\": {\"attr\": \"layer\", \"in\": [\"Middle Layer\", \"Upper Layer\"]}}")).andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("select count(*) from obligation_change c join obligation o on o.id = c.obligation_id "
                + "where o.code = ? and c.detail -> 'fields' -> 'applicability' is not null", Integer.class, code), "the same rule again changes nothing");
    }

    private org.springframework.test.web.servlet.RequestBuilder applicability(String code, String body) {
        return put("/api/admin/obligations/" + code + "/applicability").contentType(MediaType.APPLICATION_JSON).content(body)
                .with(user("editor")).with(csrf());
    }

    // ---------- A12 coverage, targets, reports, queue ----------

    @Test
    void coverageIsPublicAndTargetsAreTheEditors() throws Exception {
        mvc.perform(get("/api/review-coverage")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.entityType == 'NBFC')].liveDuties").value(everyItem(greaterThan(0))))
                .andExpect(jsonPath("$[?(@.entityType == 'NBFC')].reviewed").value(everyItem(greaterThan(0))))
                .andExpect(jsonPath("$[?(@.entityType == 'NBFC')].targetPercent").isEmpty());
        mvc.perform(target("NBFC", "{\"targetPercent\": 101}")).andExpect(status().isBadRequest());
        mvc.perform(target("NOPE", "{\"targetPercent\": 10}")).andExpect(status().isNotFound());
        mvc.perform(target("NBFC", "{\"targetPercent\": 50, \"targetBy\": \"2027-03-31\", \"note\": \"Start with KYC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetPercent").value(50))
                .andExpect(jsonPath("$.targetBy").value("2027-03-31"));
        mvc.perform(get("/api/review-coverage")).andExpect(jsonPath("$[?(@.entityType == 'NBFC')].note").value("Start with KYC"));
        mvc.perform(delete("/api/admin/review-targets/NBFC").with(user("editor")).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/review-coverage")).andExpect(jsonPath("$[?(@.entityType == 'NBFC')].targetPercent").isEmpty());
    }

    private org.springframework.test.web.servlet.RequestBuilder target(String type, String body) {
        return put("/api/admin/review-targets/" + type).contentType(MediaType.APPLICATION_JSON).content(body).with(user("editor")).with(csrf());
    }

    @Test
    void readersReportErrorsAndEditorsSeeThemBesideTheDuty() throws Exception {
        String code = jdbc.queryForObject("select o.code from obligation o join document d on d.id = o.document_id "
                + "where d.code = 'kyc' and o.retired_at is null order by o.sort_order limit 1", String.class);
        mvc.perform(report(code, "too short", null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Tell us a little more: at least 10 characters."));
        mvc.perform(report("nope", "The date in this duty is wrong.", null)).andExpect(status().isBadRequest());
        mvc.perform(report("x".repeat(500), "The date in this duty is wrong.", null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Choose the duty this report is about.")); // not echoed back
        mvc.perform(report(code, "x".repeat(2001), null)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/reports").contentType(MediaType.APPLICATION_JSON)
                .content("{\"obligationCode\":\"" + code + "\",\"message\":\"The date in this duty is wrong.\"}"))
                .andExpect(status().isForbidden()); // no CSRF
        mvc.perform(report(code, "  The date in this duty is wrong.  ", "asha@example.com")).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.token").value(matchesPattern("[A-Za-z0-9_-]{43}")));

        MvcResult list = mvc.perform(get("/api/admin/reports").with(user("editor"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].obligationCode").value(code))
                .andExpect(jsonPath("$.items[0].message").value("The date in this duty is wrong."))
                .andExpect(jsonPath("$.items[0].contactMasked").value("a***@example.com"))
                .andExpect(jsonPath("$.items[0].contact").doesNotExist())
                .andExpect(jsonPath("$.items[0].type").value("other"))
                .andExpect(jsonPath("$.items[0].status").value("received")).andReturn();
        long id = json.readTree(list.getResponse().getContentAsString()).at("/items/0/id").asLong();
        mvc.perform(get("/api/admin/review/items/" + code).with(user("editor")))
                .andExpect(jsonPath("$.reportsNew").value(1)).andExpect(jsonPath("$.reportsTotal").value(1));
        mvc.perform(put("/api/admin/reports/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"done\"}")
                .with(user("editor")).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("no_change"));
        mvc.perform(get("/api/admin/obligations/" + code + "/reports").with(user("editor")))
                .andExpect(jsonPath("$[0].status").value("no_change"));
        mvc.perform(get("/api/admin/reports")).andExpect(status().isUnauthorized());
    }

    private org.springframework.test.web.servlet.RequestBuilder report(String code, String message, String contact) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("obligationCode", code); body.put("message", message);
        if (contact != null) body.put("contact", contact);
        return post("/api/reports").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    @Test
    void theReviewQueueShowsRbiTextBesideTheDuty() throws Exception {
        MvcResult r = mvc.perform(get("/api/admin/review/queue").param("entityType", "NBFC").param("size", "100").with(user("editor")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(greaterThan(0)))
                .andExpect(jsonPath("$.items[0].code").exists())
                .andExpect(jsonPath("$.items[0].reviewState").value("unchecked"))
                .andExpect(jsonPath("$.items[0].row").doesNotExist())
                .andExpect(jsonPath("$.items[0].dueText").exists())
                .andExpect(jsonPath("$.items[0].applicabilityFrom").exists())
                .andReturn();
        JsonNode page = json.readTree(r.getResponse().getContentAsString());
        assertTrue(page.get("items").size() <= 100);
        mvc.perform(get("/api/admin/review/queue").param("entityType", "XYZ").with(user("editor"))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/review/queue").param("state", "maybe").with(user("editor"))).andExpect(status().isBadRequest());

        // A duty whose document has stored RBI text: the cited paragraph is beside it.
        String withText = jdbc.queryForObject("""
                select o.code from obligation o join document d on d.id = o.document_id
                  join chapter c on c.document_id = d.id join paragraph p on p.chapter_id = c.id
                 where o.para = p.no and p.body not ilike 'in short%' and o.retired_at is null
                 order by o.id limit 1""", String.class);
        mvc.perform(get("/api/admin/review/items/" + withText).with(user("editor")))
                .andExpect(jsonPath("$.textStored").value(true))
                .andExpect(jsonPath("$.paragraphs[0].text").isNotEmpty());
        mvc.perform(get("/api/admin/review/queue").param("document", "kyc").with(user("editor")))
                .andExpect(jsonPath("$.items[*].documentCode").value(everyItem(is("kyc"))));
    }
}
