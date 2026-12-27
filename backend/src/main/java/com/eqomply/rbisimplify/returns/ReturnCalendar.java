package com.eqomply.rbisimplify.returns;

import com.eqomply.rbisimplify.export.IcsWriter.CalendarEvent;
import com.eqomply.rbisimplify.obligation.DueFrequency;
import com.eqomply.rbisimplify.obligation.DueKind;
import com.eqomply.rbisimplify.obligation.DueRule;
import com.eqomply.rbisimplify.obligation.DueSchedule;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Checked due rules of returns as calendar events: a repeating rule whose wording names exact days (monthly,
 * quarterly, half-yearly or annual) becomes one repeating event per day of the month it names, starting at its next
 * date; a fixed date today or later becomes one event. Anything looser is left out. UIDs are built from RBI's S.No.,
 * so a calendar that imports the file again updates the events. Pure.
 */
public final class ReturnCalendar {
    private ReturnCalendar() {}

    static final String DOMAIN = "@rbi-simplify";
    private static final Set<DueFrequency> CALENDAR_FREQUENCIES =
            EnumSet.of(DueFrequency.MONTHLY, DueFrequency.QUARTERLY, DueFrequency.HALF_YEARLY, DueFrequency.ANNUAL);
    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;
    private static final int LAST_SAFE_DAY = 28;

    /** One repeat: the day of the month its wording names (its UID part), an RRULE value and its first date. */
    public record Repeat(int day, String rrule, LocalDate first) {}

    /** What a return's calendar entry says, apart from its dates. */
    public record Entry(String sno, String summary, String description, String url) {}

    /** True when the rule gives at least one calendar event from {@code today}. */
    public static boolean inCalendar(DueRule r, LocalDate today) {
        if (r == null) return false;
        if (r.kind() == DueKind.FIXED) return r.dueOn() != null && !r.dueOn().isBefore(today);
        return !repeats(r, today).isEmpty();
    }

    public static List<CalendarEvent> events(Entry e, DueRule r, LocalDate today) {
        if (r == null) return List.of();
        if (r.kind() == DueKind.FIXED) {
            if (r.dueOn() == null || r.dueOn().isBefore(today)) return List.of();
            return List.of(new CalendarEvent(uid(e.sno(), "due-" + DAY.format(r.dueOn())), r.dueOn(), e.summary(), e.description(), e.url()));
        }
        return repeats(r, today).stream().map(p -> new CalendarEvent(uid(e.sno(), "day-" + p.day()), p.first(), e.summary(),
                e.description(), e.url(), p.rrule())).toList();
    }

    /**
     * The repeats of a rule: one per day of the month its wording names, months listed unless it is every month.
     * Days 29 to 31 use the last of 28..day that the month has (BYSETPOS=-1), so a short month falls on its last day,
     * as the site's next date does. "Before the 1st" is the last day of the month before. "Before" a day after the 28th
     * is left out: no repeat rule says "the day before the month's last day, or the day before the 30th".
     */
    public static List<Repeat> repeats(DueRule r, LocalDate today) {
        if (r.kind() != DueKind.RECURRING || !CALENDAR_FREQUENCIES.contains(r.frequency())) return List.of();
        Optional<DueSchedule> found = DueSchedule.of(r);
        if (found.isEmpty()) return List.of();
        DueSchedule s = found.get();
        LocalDate start = r.effectiveFrom() != null && r.effectiveFrom().isAfter(today) ? r.effectiveFrom() : today;
        List<Repeat> out = new ArrayList<>();
        for (Map.Entry<Integer, SortedSet<Integer>> g : s.monthsByDay().entrySet()) {
            int day = g.getKey();
            SortedSet<Integer> months = g.getValue();
            String byDay;
            SortedSet<Integer> ruleMonths = months;
            if (s.dayBefore() && day == 1) {
                ruleMonths = months.stream().map(m -> m == 1 ? 12 : m - 1).collect(Collectors.toCollection(TreeSet::new));
                byDay = "BYMONTHDAY=-1";
            } else if (s.dayBefore() && day > LAST_SAFE_DAY) {
                return List.of();
            } else {
                int d = s.dayBefore() ? day - 1 : day;
                byDay = d <= LAST_SAFE_DAY ? "BYMONTHDAY=" + d
                        : "BYMONTHDAY=" + IntStream.rangeClosed(LAST_SAFE_DAY, d).mapToObj(String::valueOf).collect(Collectors.joining(","))
                          + ";BYSETPOS=-1";
            }
            String byMonth = ruleMonths.size() == 12 ? "" : ";BYMONTH=" + ruleMonths.stream().map(String::valueOf).collect(Collectors.joining(","));
            List<DueSchedule.Day> days = months.stream().map(m -> new DueSchedule.Day(m, day)).toList();
            LocalDate first = new DueSchedule(s.frequency(), days, s.dayBefore()).next(start);
            if (first != null) out.add(new Repeat(day, "FREQ=MONTHLY" + byMonth + ";" + byDay, first));
        }
        return out;
    }

    /** "return-226.4-day-15@rbi-simplify", "return-12-due-20270331@rbi-simplify". */
    static String uid(String sno, String kind) {
        return "return-" + sno.replaceAll("[^A-Za-z0-9._-]", "-") + "-" + kind + DOMAIN;
    }
}
