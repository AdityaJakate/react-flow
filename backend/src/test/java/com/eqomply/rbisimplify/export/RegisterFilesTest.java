package com.eqomply.rbisimplify.export;

import com.eqomply.rbisimplify.common.PublicLinks;
import com.eqomply.rbisimplify.document.Dtos.*;
import com.eqomply.rbisimplify.export.IcsWriter.CalendarEvent;
import com.eqomply.rbisimplify.obligation.GateState;
import com.eqomply.rbisimplify.obligation.SourceTag;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The register's CSV rows and calendar events from a fixed snapshot. */
class RegisterFilesTest {
    static final LocalDate TODAY = LocalDate.of(2026, 12, 26);
    static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    static DocumentSummary doc(String code, String title, LocalDate effectiveOn) {
        return new DocumentSummary(code, "Master Direction", title + " (full)", title, "RBI/2025-26/1", LocalDate.of(2025, 11, 28), null,
                "In force", null, null, "https://www.rbi.org.in/Scripts/x.aspx?Id=1", null, null, false, null, null, null, "IN_FORCE",
                null, effectiveOn, null, null, null, null, null, true, null, null, null, null);
    }

    static ObligationView duty(String code, String doc, String title, DueRuleView due, String tag, String reviewedBy) {
        return new ObligationView(code, doc, "KYC Directions", "12, 14", title, "Plain " + title, null, List.of(), null, "ai", true,
                new SourceTagView(tag, reviewedBy, reviewedBy == null ? null : Instant.parse("2026-12-20T05:00:00Z")), null, due, null,
                "return", List.of("cco", "board"), "rules", false, "inherited");
    }

    static DueRuleView fixed(String on) { return new DueRuleView("fixed", null, null, null, LocalDate.parse(on), null, null, null, "12"); }

    static RegisterSnapshot snapshot(GateState gate) {
        DueRuleView quarterly = new DueRuleView("recurring", "quarterly", null, "By the 15th of the month after each quarter", null,
                LocalDate.of(2026, 4, 1), "31 March", "By the 15th of the month after each quarter", "12");
        List<ObligationView> rows = List.of(
                duty("o1", "kyc", "=Report frauds", new DueRuleView("undated", null, null, null, null, null, null, null, "12"), "REVIEWED", "asha@x.in"),
                duty("o2", "kyc", "File the return", quarterly, "RBI_TEXT", null),
                duty("o3", "kyc", "Board, approve the policy", fixed("2027-03-31"), "OUR_MAPPING", null),
                duty("o4", "kyc", "Old deadline", fixed("2026-03-31"), "RBI_TEXT", null));
        List<TakesEffectEvent> events = List.of(
                new TakesEffectEvent("kyc", "KYC Directions", "o9", "Follow the new rules", LocalDate.of(2027, 4, 1)),
                new TakesEffectEvent("kyc", "KYC Directions", "o10", "Left out (AI)", LocalDate.of(2027, 4, 1)),
                new TakesEffectEvent("new", "New Directions", null, "Takes effect", LocalDate.of(2027, 1, 1)),
                new TakesEffectEvent("past", "Past Directions", null, "Takes effect", LocalDate.of(2026, 1, 1)));
        return new RegisterSnapshot(rows, Map.of("kyc", doc("kyc", "KYC Directions", LocalDate.of(2025, 11, 28)),
                "new", doc("new", "New Directions", LocalDate.of(2027, 1, 1))), events,
                Map.of("o9", new SourceTag(SourceTag.Kind.RBI_TEXT, null, null)), "NBFC", false, TODAY, LocalDate.of(2026, 12, 22), gate);
    }

    static final GateState UNMET = new GateState(false, List.of("55.7% ..."),
            "This register is still being checked: 55.7% of duties have no due date yet.");

    @Test
    void csvRowsAreSortedByDueDateAndCarryTheTrailingLines() {
        List<List<String>> rows = RegisterCsv.rows(snapshot(UNMET), IST);
        assertEquals(List.of("No lines left out."), rows.get(0), "the first line says what was left out");
        assertEquals(RegisterCsv.HEADER, rows.get(1));
        assertEquals(List.of("o4", "o2", "o3", "o1"), rows.subList(2, 6).stream().map(r -> r.get(0)).toList(),
                "dated first, soonest first (the passed date too), undated last");
        List<String> quarterly = rows.get(3);
        assertEquals("File the return", quarterly.get(1));
        assertEquals("Return", quarterly.get(3));
        assertEquals("Chief Compliance Officer, Board", quarterly.get(4));
        assertEquals("By the 15th of the month after each quarter · Figures as on 31 March", quarterly.get(5), "the wording says it best");
        assertEquals("2027-01-15", quarterly.get(6));
        assertEquals("Quarterly", quarterly.get(7));
        assertEquals("2026-04-01", quarterly.get(8), "the duty's own start");
        assertEquals("KYC Directions", quarterly.get(9));
        assertEquals("RBI/2025-26/1", quarterly.get(10));
        assertEquals("12, 14", quarterly.get(11));
        assertEquals("In force", quarterly.get(12));
        assertEquals("RBI text", quarterly.get(13));
        assertEquals("https://www.rbi.org.in/Scripts/x.aspx?Id=1", quarterly.get(14));
        List<String> undated = rows.get(5);
        assertEquals("Undated: check para 12", undated.get(5));
        assertEquals("", undated.get(6));
        assertEquals("2025-11-28", undated.get(8), "the document's start when the duty has none");
        assertEquals("Checked by an editor · 20 Dec 2026", undated.get(13));
        assertEquals("Date passed: 31 Mar 2026", rows.get(2).get(5));
        int n = rows.size();
        assertEquals(List.of(), rows.get(n - 4));
        assertEquals(List.of("Independent site, not affiliated with RBI. RBI text read on 22 Dec 2026. Always check RBI's own page before acting."),
                rows.get(n - 3));
        assertEquals(List.of(UNMET.line()), rows.get(n - 2));
        assertEquals(List.of("Exported on 26 Dec 2026 for NBFC. AI drafts are left out."), rows.get(n - 1));

        String csv = CsvWriter.write(rows);
        assertTrue(csv.contains("\r\no1,'=Report frauds,"), "formula guard on the title");
    }

    @Test
    void calendarHoldsTodayAndLaterOnlyWithStableUids() {
        List<CalendarEvent> events = RegisterCalendar.events(snapshot(UNMET), new PublicLinks("https://rbi.example.com/"), IST);
        assertEquals(List.of("new-effective-20270101@rbi-simplify", "o3-due-20270331@rbi-simplify", "o9-takes-effect-20270401@rbi-simplify"),
                events.stream().map(CalendarEvent::uid).toList(),
                "the passed due date, the past document date and the AI event without a tag are left out");
        CalendarEvent due = events.get(1);
        assertEquals("Due: Board, approve the policy", due.summary());
        assertEquals("https://rbi.example.com/documents/kyc", due.url());
        assertTrue(due.description().contains("Para 12, 14."));
        assertTrue(due.description().contains("Source: Our mapping."));
        assertTrue(due.description().endsWith("Always check RBI's own page before acting."));
        assertEquals("In force: New Directions", events.get(0).summary());

        List<CalendarEvent> noBase = RegisterCalendar.events(snapshot(UNMET), new PublicLinks(""), IST);
        assertEquals("https://www.rbi.org.in/Scripts/x.aspx?Id=1", noBase.get(1).url(), "RBI's page without PUBLIC_BASE_URL");

        String ics = IcsWriter.write("RBI Simplify dates", Instant.parse("2026-12-26T06:30:00Z"), events);
        IcsReader.Calendar cal = IcsReader.read(ics);
        assertEquals(3, cal.events().size());
        assertEquals("Due: Board, approve the policy", cal.events().get(1).get("SUMMARY"));
        assertEquals("20270331", cal.events().get(1).get("DTSTART;VALUE=DATE"));
    }

    @Test
    void uidsKeepOnlySafeCharacters() {
        assertEquals("a-b-c-due-20270101@rbi-simplify", RegisterCalendar.uid("a b/c", "due", LocalDate.of(2027, 1, 1)));
    }
}
