package com.eqomply.rbisimplify.returns;

import com.eqomply.rbisimplify.export.IcsReader;
import com.eqomply.rbisimplify.export.IcsWriter;
import com.eqomply.rbisimplify.export.IcsWriter.CalendarEvent;
import com.eqomply.rbisimplify.obligation.DueFrequency;
import com.eqomply.rbisimplify.obligation.DueKind;
import com.eqomply.rbisimplify.obligation.DueRule;
import com.eqomply.rbisimplify.obligation.DueRuleParser;
import com.eqomply.rbisimplify.obligation.DueText;
import com.eqomply.rbisimplify.returns.ReturnCalendar.Repeat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** A6 part 2: a checked due rule becomes calendar repeats that fall on exactly the days the site shows. */
class ReturnCalendarTest {
    static final LocalDate TODAY = LocalDate.of(2026, 12, 26);

    static DueRule rule(String wording) { return DueRuleParser.parse(wording, null, null, "12"); }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "Monthly, by the 7th of the following month|FREQ=MONTHLY;BYMONTHDAY=7|2027-01-07",
            "Quarterly, by the 15th of the month after each quarter|FREQ=MONTHLY;BYMONTH=1,4,7,10;BYMONTHDAY=15|2027-01-15",
            "Half-yearly, by the 30th of the month after each half year|FREQ=MONTHLY;BYMONTH=4,10;BYMONTHDAY=28,29,30;BYSETPOS=-1|2027-04-30",
            "Annually, by September 30|FREQ=MONTHLY;BYMONTH=9;BYMONTHDAY=28,29,30;BYSETPOS=-1|2027-09-30",
            "Monthly, by the 31st|FREQ=MONTHLY;BYMONTHDAY=28,29,30,31;BYSETPOS=-1|2026-12-31",
            "Monthly, before the 10th|FREQ=MONTHLY;BYMONTHDAY=9|2027-01-09",
            "Monthly, before the 1st|FREQ=MONTHLY;BYMONTHDAY=-1|2026-12-31"})
    void anExactRepeatingRuleIsOneRepeatStartingAtItsNextDate(String wording, String rrule, LocalDate first) {
        DueRule r = rule(wording);
        assertEquals(DueKind.RECURRING, r.kind(), wording);
        List<Repeat> repeats = ReturnCalendar.repeats(r, TODAY);
        assertEquals(1, repeats.size(), wording);
        assertEquals(rrule, repeats.get(0).rrule());
        assertEquals(first, repeats.get(0).first());
        assertEquals(DueText.nextDueOn(r, TODAY), first, "the calendar starts where the site's next date is");
        assertTrue(ReturnCalendar.inCalendar(r, TODAY));
    }

    @Test
    void twoNamedDatesOnDifferentDaysAreTwoRepeats() {
        DueRule r = rule("Half-yearly, by March 31 and September 30");
        List<Repeat> repeats = ReturnCalendar.repeats(r, TODAY);
        assertEquals(List.of("FREQ=MONTHLY;BYMONTH=9;BYMONTHDAY=28,29,30;BYSETPOS=-1",
                "FREQ=MONTHLY;BYMONTH=3;BYMONTHDAY=28,29,30,31;BYSETPOS=-1"), repeats.stream().map(Repeat::rrule).toList());
        assertEquals(List.of(30, 31), repeats.stream().map(Repeat::day).toList(), "ordered by day: stable UIDs");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "Within 15 days from the end of each quarter",
            "Monthly, within 7 working days",
            "Quarterly",
            "Weekly, by Friday",
            "Every Friday",
            "Fortnightly, by the 5th",
            "Annually, as on March 31",
            "Monthly, before the 30th",
            "Ongoing"})
    void looserWordingGivesNoCalendarEntry(String wording) {
        DueRule r = rule(wording);
        assertEquals(List.of(), ReturnCalendar.repeats(r, TODAY), wording + " -> " + r);
        assertFalse(ReturnCalendar.inCalendar(r, TODAY));
    }

    @Test
    void aFixedDateIsOneEventOnlyWhenItIsTodayOrLater() {
        ReturnCalendar.Entry e = new ReturnCalendar.Entry("12", "Due: DNBS10 Return", "RBI's wording", "https://example.com/documents/x");
        DueRule later = DueRule.fixed(LocalDate.of(2027, 3, 31));
        List<CalendarEvent> one = ReturnCalendar.events(e, later, TODAY);
        assertEquals(1, one.size());
        assertNull(one.get(0).rrule());
        assertEquals("return-12-due-20270331@rbi-simplify", one.get(0).uid());
        assertEquals(List.of(), ReturnCalendar.events(e, DueRule.fixed(LocalDate.of(2026, 12, 1)), TODAY));
        assertTrue(ReturnCalendar.inCalendar(DueRule.fixed(TODAY), TODAY));
    }

    @Test
    void theCalendarParsesBackWithItsRepeatRulesAndStableUids() {
        ReturnCalendar.Entry e = new ReturnCalendar.Entry("226.4", "Due: Internal Ombudsman return, a long name with, commas; and semicolons",
                "RBI's wording: Quarterly, by the 15th of the month after each quarter (para 12 of X).\nChecked by editor on 26 Dec 2026.", null);
        List<CalendarEvent> events = ReturnCalendar.events(e, rule("Quarterly, by the 15th of the month after each quarter"), TODAY);
        String ics = IcsWriter.write("RBI returns: checked due dates", Instant.parse("2026-12-26T06:30:00Z"), events);
        IcsReader.Calendar cal = IcsReader.read(ics);
        assertEquals(1, cal.events().size());
        Map<String, String> ev = cal.events().get(0);
        assertEquals("return-226.4-day-15@rbi-simplify", ev.get("UID"));
        assertEquals("20270115", ev.get("DTSTART;VALUE=DATE"));
        assertEquals("FREQ=MONTHLY;BYMONTH=1,4,7,10;BYMONTHDAY=15", ev.get("RRULE"));
        assertEquals(e.summary(), ev.get("SUMMARY"));
        assertTrue(ev.get("DESCRIPTION").contains("\nChecked by editor"));
    }

    /**
     * Every repeat, expanded over three years by a small reader of the RRULE parts used here, falls on exactly the
     * dates the site's next-date rule gives, one after another.
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "Monthly, by the 7th of the following month", "Quarterly, by the 15th of the month after each quarter",
            "Half-yearly, by the 30th of the month after each half year", "Annually, by September 30", "Monthly, by the 31st",
            "Monthly, before the 1st", "Half-yearly, by March 31 and September 30", "Quarterly, by June 15, September 15, December 15 and March 15"})
    void theRepeatRulesFallOnTheSameDaysAsTheSitesNextDates(String wording) {
        DueRule r = rule(wording);
        assertEquals(DueKind.RECURRING, r.kind());
        TreeSet<LocalDate> fromCalendar = new TreeSet<>();
        for (Repeat p : ReturnCalendar.repeats(r, TODAY)) fromCalendar.addAll(expand(p.rrule(), p.first(), TODAY.plusYears(3)));
        TreeSet<LocalDate> fromSite = new TreeSet<>();
        for (LocalDate d = DueText.nextDueOn(r, TODAY); d != null && d.isBefore(TODAY.plusYears(3)); d = DueText.nextDueOn(r, d.plusDays(1)))
            fromSite.add(d);
        assertFalse(fromSite.isEmpty());
        assertEquals(fromSite, fromCalendar);
    }

    /** FREQ=MONTHLY with BYMONTH, BYMONTHDAY (a list, or -1) and BYSETPOS=-1: the parts ReturnCalendar writes. */
    static List<LocalDate> expand(String rrule, LocalDate from, LocalDate until) {
        Map<String, String> parts = new HashMap<>();
        for (String p : rrule.split(";")) parts.put(p.split("=")[0], p.split("=")[1]);
        assertEquals("MONTHLY", parts.get("FREQ"));
        Set<Integer> months = new HashSet<>();
        if (parts.containsKey("BYMONTH")) for (String m : parts.get("BYMONTH").split(",")) months.add(Integer.parseInt(m));
        List<Integer> days = Arrays.stream(parts.get("BYMONTHDAY").split(",")).map(Integer::parseInt).toList();
        boolean last = "-1".equals(parts.get("BYSETPOS"));
        List<LocalDate> out = new ArrayList<>();
        for (YearMonth ym = YearMonth.from(from); !ym.atDay(1).isAfter(until); ym = ym.plusMonths(1)) {
            if (!months.isEmpty() && !months.contains(ym.getMonthValue())) continue;
            List<LocalDate> set = new ArrayList<>();
            for (int d : days) {
                int day = d < 0 ? ym.lengthOfMonth() + 1 + d : d;
                if (day >= 1 && day <= ym.lengthOfMonth()) set.add(ym.atDay(day));
            }
            Collections.sort(set);
            if (last && !set.isEmpty()) set = List.of(set.get(set.size() - 1));
            for (LocalDate d : set) if (!d.isBefore(from) && d.isBefore(until)) out.add(d);
        }
        return out;
    }

    @Test
    void theSummaryNamesTheCodeOnceAndStaysShort() {
        assertEquals("DNBS01- Important Financial Parameters - Quarterly",
                ReturnsService.summaryName("DNBS01", "DNBS01- Important Financial Parameters - Quarterly"));
        assertEquals("RAQ Risk Assessment Questionnaire", ReturnsService.summaryName("RAQ", "Risk Assessment Questionnaire"));
        assertEquals("Form A", ReturnsService.summaryName(null, "Form A"));
        String longName = "Return on " + "very long words ".repeat(12);
        String cut = ReturnsService.shortName(longName);
        assertTrue(cut.length() <= 120 && cut.endsWith("..."), cut);
    }

    @Test
    void onlyMonthlyQuarterlyHalfYearlyAndAnnualRulesRepeatInTheCalendar() {
        DueRule weekly = DueRule.recurring(DueFrequency.WEEKLY, "by the 5th").withSource("by the 5th", "1", null);
        assertEquals(List.of(), ReturnCalendar.repeats(weekly, TODAY));
        assertEquals(List.of(), ReturnCalendar.repeats(DueRule.event(15, "the end of the quarter"), TODAY));
    }
}
