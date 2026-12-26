package com.eqomply.rbisimplify.obligation;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The exact days a repeating duty falls due, when its wording names them: one day of the month ("by the 7th", "By the
 * 15th of the month after each quarter") or its calendar dates ("By September 30 each year", "June 15 and December
 * 15"). Anything looser ("within 7 working days", "as on March 31") has no schedule, so a date is never a guess. The
 * same rules as the frontend's nextDueOn (format.ts). A day past a month's end falls on its last day; "before the 15th"
 * means the 14th. Pure.
 *
 * @param days      each (month, day) a year, months 1 to 12
 * @param dayBefore the wording says "before" (not "on or before"): the day before each named day
 */
public record DueSchedule(DueFrequency frequency, List<Day> days, boolean dayBefore) {

    /** A month (1 to 12) and a day of the month (1 to 31). */
    public record Day(int month, int day) {}

    private static final List<String> MONTH_NAMES = List.of("january", "february", "march", "april", "may", "june", "july",
            "august", "september", "october", "november", "december");
    private static final String MONTH = "(" + String.join("|", MONTH_NAMES) + ")";
    private static final int CI = Pattern.CASE_INSENSITIVE;

    private static final Pattern LOOSE = Pattern.compile("\\b(within|working|as on|as at|first|last|until|unless|or|others?|after "
            + MONTH + ")\\b", CI);
    private static final Pattern AFTER_QUARTER = Pattern.compile(
            "\\bafter (?:the end of )?(?:each|every|the) quarter\\b|\\bof the (?:following|next|succeeding) month\\b", CI);
    private static final Pattern AFTER_HALF = Pattern.compile(
            "\\bafter (?:the end of )?(?:each|every|the) (?:half|half-year|half year|six months)\\b|\\bof the (?:following|next|succeeding) month\\b", CI);
    private static final Pattern ORDINALS = Pattern.compile("\\b\\d{1,2}(?:st|nd|rd|th)\\b", CI);
    private static final Pattern MONTH_DAY = Pattern.compile("\\b" + MONTH + "\\s+(\\d{1,2})\\b", CI);
    private static final Pattern DAY_MONTH = Pattern.compile("\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?" + MONTH + "\\b", CI);
    private static final Pattern BEFORE = Pattern.compile("\\bbefore\\b", CI);
    private static final Pattern ON_OR_BEFORE = Pattern.compile("\\bon or before\\b", CI);
    private static final Pattern AND = Pattern.compile("\\band\\b", CI);
    private static final Pattern LONGER_PERIOD = Pattern.compile("\\b(quarter|half|year)", CI);

    /** Months a "by the Nth" day falls in: every month, or the month after each quarter or half-year ends. */
    private static final Map<DueFrequency, List<Integer>> MONTHS_AFTER = Map.of(
            DueFrequency.MONTHLY, List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12),
            DueFrequency.QUARTERLY, List.of(1, 4, 7, 10), DueFrequency.HALF_YEARLY, List.of(4, 10));
    /** How many calendar dates a year a wording such as "June 15 and December 15" must name. */
    private static final Map<DueFrequency, Integer> DATES_A_YEAR = Map.of(
            DueFrequency.ANNUAL, 1, DueFrequency.HALF_YEARLY, 2, DueFrequency.QUARTERLY, 4);

    /** The schedule of a recurring rule, read from its event words, else its wording; empty when they name no exact day. */
    public static Optional<DueSchedule> of(DueRule r) {
        if (r == null || r.kind() != DueKind.RECURRING || r.frequency() == null) return Optional.empty();
        for (String t : new String[]{r.event(), r.text()}) {
            if (t == null || t.isEmpty()) continue;
            DueSchedule s = read(t, r.frequency());
            if (s != null) return Optional.of(s);
        }
        return Optional.empty();
    }

    /** The first due date on or after {@code start} (looks up to two years ahead). */
    public LocalDate next(LocalDate start) {
        LocalDate best = null;
        for (int y = start.getYear(); y <= start.getYear() + 2; y++)
            for (Day d : days) {
                LocalDate on = on(y, d);
                if (!on.isBefore(start) && (best == null || on.isBefore(best))) best = on;
            }
        return best;
    }

    /** The due date in year {@code year} for one named day. */
    public LocalDate on(int year, Day d) {
        LocalDate on = dateIn(year, d.month(), d.day());
        return dayBefore ? on.minusDays(1) : on;
    }

    /** The named days grouped by day of the month, months in order: one calendar repeat rule per group. */
    public SortedMap<Integer, SortedSet<Integer>> monthsByDay() {
        SortedMap<Integer, SortedSet<Integer>> out = new TreeMap<>();
        for (Day d : days) out.computeIfAbsent(d.day(), k -> new TreeSet<>()).add(d.month());
        return out;
    }

    private static DueSchedule read(String text, DueFrequency frequency) {
        if (LOOSE.matcher(text).find()) return null;
        boolean before = BEFORE.matcher(text).find() && !ON_OR_BEFORE.matcher(text).find();
        List<Day> dates = calendarDates(text);
        if (!dates.isEmpty())
            return Objects.equals(dates.size(), DATES_A_YEAR.get(frequency)) ? new DueSchedule(frequency, dates, before) : null;
        // "and" joins several days or duties ("9th, 16th, 23rd and"), which only named dates may do.
        if (AND.matcher(text).find()) return null;
        if (frequency == DueFrequency.QUARTERLY && !AFTER_QUARTER.matcher(text).find()) return null;
        if (frequency == DueFrequency.HALF_YEARLY && !AFTER_HALF.matcher(text).find()) return null;
        if (frequency == DueFrequency.MONTHLY && LONGER_PERIOD.matcher(text).find()) return null;
        List<Integer> months = MONTHS_AFTER.get(frequency);
        Integer day = dayOfMonth(text);
        if (months == null || day == null) return null;
        return new DueSchedule(frequency, months.stream().map(m -> new Day(m, day)).toList(), before);
    }

    /** Every calendar date a wording names: "September 30", "15 July", "the 30th of June". */
    private static List<Day> calendarDates(String text) {
        List<Day> out = new ArrayList<>();
        Matcher a = MONTH_DAY.matcher(text);
        while (a.find()) add(out, a.group(1), a.group(2));
        Matcher b = DAY_MONTH.matcher(text);
        while (b.find()) add(out, b.group(2), b.group(1));
        return out;
    }

    private static void add(List<Day> out, String month, String day) {
        int d = Integer.parseInt(day);
        if (d >= 1 && d <= 31) out.add(new Day(MONTH_NAMES.indexOf(month.toLowerCase(Locale.ROOT)) + 1, d));
    }

    /** The one day of the month a wording names, or null when it names none or several. */
    private static Integer dayOfMonth(String text) {
        Matcher m = ORDINALS.matcher(text);
        Integer found = null;
        int count = 0;
        while (m.find()) {
            count++;
            found = Integer.parseInt(m.group().replaceAll("\\D", ""));
        }
        return count == 1 && found >= 1 && found <= 31 ? found : null;
    }

    /** Day d of a month, moved back to the month's last day when the month is shorter. */
    private static LocalDate dateIn(int year, int month, int day) {
        YearMonth ym = YearMonth.of(year, month);
        return ym.atDay(Math.min(day, ym.lengthOfMonth()));
    }
}
