package com.eqomply.rbisimplify.export;

import com.eqomply.rbisimplify.common.PublicLinks;
import com.eqomply.rbisimplify.digest.Digest;
import com.eqomply.rbisimplify.digest.DigestEmails;
import com.eqomply.rbisimplify.document.Dtos.*;
import com.eqomply.rbisimplify.obligation.SourceTag;
import com.eqomply.rbisimplify.successor.SuccessorLines;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Where retired duties went, in the changes CSV, the calendar and the weekly email. TEST DATA: duties written for this test. */
class RetiredDutyFilesTest {
    static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    static final SuccessorView CARRIED = new SuccessorView("carried_into", "md-2-7", "Report frauds within 7 days", "md-2", "Fraud Directions",
            LocalDate.of(2026, 4, 1), "rules", null, "Carried into md-2-7");
    static final SuccessorView DROPPED = new SuccessorView("dropped_by_rbi", null, null, null, null, LocalDate.of(2026, 6, 1), "rules", null,
            "Dropped by RBI on 1 Jun 2026");

    static ObligationView retired(String code, String kind, SuccessorView s, LocalDate dueOn) {
        return new ObligationView(code, "mc-1", "Old circular", "3", "Report frauds within 14 days", null, null, List.of(), dueOn, "editor",
                false, new SourceTagView(kind, "asha", Instant.parse("2026-01-01T00:00:00Z")), null,
                new DueRuleView("fixed", null, null, null, dueOn, null, null, null, "3"), null, null, List.of(), null, false, null, null, null,
                "entity", null, null, null, null, s);
    }

    @Test
    void theCalendarCancelsWithTheSameUid() {
        List<IcsWriter.CalendarEvent> events = RegisterCalendar.cancelled(List.of(
                retired("mc-1-1", "REVIEWED", CARRIED, LocalDate.of(2027, 3, 31)),
                retired("mc-1-2", "REVIEWED", CARRIED, LocalDate.of(2026, 1, 31)),
                retired("mc-1-3", "AI_UNCHECKED", CARRIED, LocalDate.of(2027, 3, 31)),
                retired("mc-1-4", "REVIEWED", null, LocalDate.of(2027, 3, 31))), TODAY, new PublicLinks("https://rbi.example.com"), IST, null);
        assertEquals(1, events.size(), "a past date, an AI draft the calendar never held and a duty with no successor row give none");
        IcsWriter.CalendarEvent e = events.get(0);
        assertEquals(RegisterCalendar.uid("mc-1-1", "due", LocalDate.of(2027, 3, 31)), e.uid());
        assertEquals(IcsWriter.CalendarEvent.CANCELLED, e.status());
        assertEquals("Cancelled: Due: Report frauds within 14 days", e.summary());
        assertTrue(e.description().startsWith("Carried into md-2-7 (Report frauds within 7 days).\nThis duty no longer applies."));
        String ics = IcsWriter.write("x", Instant.parse("2026-12-29T00:00:00Z"), events);
        assertTrue(ics.contains("STATUS:CANCELLED\r\nSUMMARY:Cancelled: Due:"), ics);
        assertFalse(IcsWriter.write("x", Instant.EPOCH, List.of(new IcsWriter.CalendarEvent("u", TODAY, "s", null, null))).contains("STATUS:"));
    }

    @Test
    void theChangesCsvFillsReplacedByForRetiredLines() {
        List<SiteChangeView> changes = List.of(
                new SiteChangeView("mc-1-1", "Report frauds within 14 days", "retired", LocalDate.of(2026, 4, 1), Instant.parse("2026-12-20T05:00:00Z"),
                        null, "md-2", "Fraud Directions"),
                new SiteChangeView("md-2-9", "Name a fraud officer", "added", null, Instant.parse("2026-12-20T05:00:00Z"), null, "md-2", "Fraud Directions"),
                new SiteChangeView("ai-3", "An AI draft", "added", null, Instant.parse("2026-12-20T05:00:00Z"), null, "md-2", "Fraud Directions"),
                new SiteChangeView("mc-1-5", "Keep a fraud log", "retired", null, Instant.parse("2026-12-21T05:00:00Z"), null, "md-2", "Fraud Directions"));
        Map<String, SourceTag> tags = Map.of(
                "mc-1-1", new SourceTag(SourceTag.Kind.REVIEWED, "asha", Instant.EPOCH),
                "md-2-9", new SourceTag(SourceTag.Kind.RBI_TEXT, null, null),
                "ai-3", new SourceTag(SourceTag.Kind.AI_UNCHECKED, null, null),
                "mc-1-5", new SourceTag(SourceTag.Kind.REVIEWED, null, null));
        List<List<String>> rows = ChangesCsv.rows(changes, tags, Map.of("mc-1-1", CARRIED), LocalDate.of(2026, 12, 1), null, "Exported.", IST);
        assertEquals(List.of(ExportGate.leftOutLine(1, 0)), rows.get(0), "the AI draft, counted");
        assertEquals(ChangesCsv.HEADER, rows.get(1));
        assertEquals("Carried into md-2-7: Report frauds within 7 days", rows.get(2).get(7));
        assertEquals("2026-12-20", rows.get(2).get(4), "the day in India");
        assertEquals("", rows.get(3).get(7), "an added line has nothing in Replaced by");
        assertEquals("Where it went isn't known yet", rows.get(4).get(7), "a retired line with no successor row yet");
        assertEquals(3, rows.stream().filter(r -> r.size() == 8 && !r.equals(ChangesCsv.HEADER)).count(), "the AI draft is left out");
    }

    @Test
    void theWeeklyEmailListsThem() {
        Digest d = new Digest("NBFC", TODAY, List.of(), false, List.of(), 0, 0, null, "https://rbi.example.com", 0, 0,
                List.of(new Digest.RetiredItem("Report frauds within 14 days", "Old circular", SuccessorLines.sentence(CARRIED), "https://rbi.example.com/documents/mc-1"),
                        new Digest.RetiredItem("Keep a fraud log", "Old circular", SuccessorLines.sentence(DROPPED), null)), 3);
        var mail = DigestEmails.digest("a@example.com", d, "https://rbi.example.com/stop", "https://rbi.example.com/api/one");
        assertTrue(mail.text().contains("No longer apply, and where they went\n- Report frauds within 14 days (Old circular): Carried into md-2-7 "
                + "(Report frauds within 7 days).\n  https://rbi.example.com/documents/mc-1\n- Keep a fraud log (Old circular): Dropped by RBI on 1 Jun 2026.\n"
                + "And 3 more"), mail.text());
        assertTrue(mail.html().contains("No longer apply, and where they went"));
        assertEquals("Where it went isn't known yet.", SuccessorLines.sentence(null));
        assertEquals("Dropped by RBI on 1 Jun 2026", SuccessorLines.replacedBy(DROPPED));
        assertNotNull(JsonNodeFactory.instance);
    }
}
