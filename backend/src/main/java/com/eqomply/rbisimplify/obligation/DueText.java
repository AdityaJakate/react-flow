package com.eqomply.rbisimplify.obligation;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * When a duty is due, in the same plain words as the frontend's {@code dueText} (frontend/src/api/format.ts), so an
 * export or an email says what the site says: "Due 31 Mar 2027", "Every quarter, by the 15th", "Within 14 days of
 * classification", "Undated: check para 12". Also the next exact date of a duty, when its wording gives one. Pure:
 * every method takes today's date. Keep it in step with format.ts (DueTextTest holds the shared cases).
 */
public final class DueText {
    private DueText() {}

    private static final String[] MONTHS = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
    private static final List<String> MONTH_NAMES = List.of("january", "february", "march", "april", "may", "june", "july",
            "august", "september", "october", "november", "december");
    private static final String MONTH = "(" + String.join("|", MONTH_NAMES) + ")";
    private static final int CI = Pattern.CASE_INSENSITIVE;

    private static final Map<DueFrequency, String> FREQUENCY_WORD = new EnumMap<>(Map.of(
            DueFrequency.DAILY, "day", DueFrequency.WEEKLY, "week", DueFrequency.FORTNIGHTLY, "fortnight",
            DueFrequency.MONTHLY, "month", DueFrequency.QUARTERLY, "quarter", DueFrequency.HALF_YEARLY, "six months",
            DueFrequency.ANNUAL, "year"));

    /** "31 Mar 2027". */
    public static String date(LocalDate d) {
        return d == null ? "" : d.getDayOfMonth() + " " + MONTHS[d.getMonthValue() - 1] + " " + d.getYear();
    }

    /** The due words, then " · Figures as on March 31" when the duty is measured at a reference date. */
    public static String withReference(DueRule r, LocalDate today) {
        String ref = reference(r);
        return ref == null ? of(r, today) : of(r, today) + " · " + ref;
    }

    /** The "as on" date figures are measured at, kept apart from the deadline; null when there is none. */
    public static String reference(DueRule r) {
        return r.referenceDate() == null ? null : "Figures as on " + r.referenceDate();
    }

    /** The due words for a rule; {@code null} reads as undated with no paragraph. */
    public static String of(DueRule r, LocalDate today) {
        if (r == null) return undated(null);
        return switch (r.kind()) {
            case FIXED -> r.dueOn() == null ? undated(r.para())
                    : r.dueOn().isBefore(today) ? "Date passed: " + date(r.dueOn()) : "Due " + date(r.dueOn());
            case RECURRING -> recurring(r, today);
            case EVENT -> event(r);
            case ONGOING -> r.effectiveFrom() != null ? "Ongoing from " + date(r.effectiveFrom()) : "Ongoing";
            case TAKES_EFFECT -> r.effectiveFrom() == null ? "Takes effect"
                    : r.effectiveFrom().isAfter(today) ? "Takes effect " + date(r.effectiveFrom()) : "In effect from " + date(r.effectiveFrom());
            case UNDATED -> undated(r.para());
        };
    }

    private static String undated(String para) {
        return hasText(para) ? "Undated: check para " + para : "Undated: check the text";
    }

    private static String recurring(DueRule r, LocalDate today) {
        // When the event is the whole wording ("Every Friday", "Every 3 years"), the wording says it best.
        if (r.frequency() == null || (hasText(r.event()) && r.event().equals(r.text())))
            return capitalise(firstNonNull(r.event(), r.text(), "Repeats"));
        List<String> parts = new ArrayList<>(List.of("Every " + FREQUENCY_WORD.get(r.frequency())));
        if (hasText(r.event())) parts.add(r.event());
        if (r.effectiveFrom() != null && r.effectiveFrom().isAfter(today)) parts.add("from " + date(r.effectiveFrom()));
        return String.join(", ", parts);
    }

    private static String event(DueRule r) {
        if (r.withinDays() != null) {
            String span = "Within " + r.withinDays() + (r.withinDays() == 1 ? " day" : " days");
            return hasText(r.event()) ? span + " of " + r.event() : span;
        }
        return capitalise(firstNonNull(r.event(), r.text(), "When it happens"));
    }

    /** The date a duty is next due, when known exactly: a fixed date, or the next date of a repeating duty; else null. */
    public static LocalDate dueDateOf(DueRule r, LocalDate today) {
        if (r == null) return null;
        if (r.kind() == DueKind.FIXED) return r.dueOn();
        return nextDueOn(r, today);
    }

    // The next date of a repeating duty: the same rules as format.ts nextDueOn, so it is never a guess.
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

    /** Months a "by the Nth" day falls in, 1-based: every month, or the month after each quarter or half-year ends. */
    private static final Map<DueFrequency, List<Integer>> MONTHS_AFTER = Map.of(
            DueFrequency.MONTHLY, List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12),
            DueFrequency.QUARTERLY, List.of(1, 4, 7, 10), DueFrequency.HALF_YEARLY, List.of(4, 10));
    /** How many calendar dates a year a wording such as "June 15 and December 15" must name. */
    private static final Map<DueFrequency, Integer> DATES_A_YEAR = Map.of(
            DueFrequency.ANNUAL, 1, DueFrequency.HALF_YEARLY, 2, DueFrequency.QUARTERLY, 4);

    private record Day(int month, int day) {}

    private record DatePattern(List<Day> days, boolean before) {}

    /**
     * The next date a repeating duty falls due, on or after today (or its start), when its wording dates it exactly:
     * one named day of the month ("by the 7th", "By the 15th of the month after each quarter") or its calendar dates
     * ("By September 30 each year"). Null for anything looser ("within 7 working days", "as on March 31").
     */
    public static LocalDate nextDueOn(DueRule r, LocalDate today) {
        if (r.kind() != DueKind.RECURRING || r.frequency() == null) return null;
        DatePattern pattern = null;
        for (String t : new String[]{r.event(), r.text()}) {
            if (!hasText(t)) continue;
            pattern = datePattern(t, r.frequency());
            if (pattern != null) break;
        }
        if (pattern == null) return null;
        LocalDate start = r.effectiveFrom() != null && r.effectiveFrom().isAfter(today) ? r.effectiveFrom() : today;
        LocalDate best = null;
        for (int y = start.getYear(); y <= start.getYear() + 2; y++) {
            for (Day d : pattern.days()) {
                LocalDate on = dateIn(y, d.month(), d.day());
                if (pattern.before()) on = on.minusDays(1);
                if (!on.isBefore(start) && (best == null || on.isBefore(best))) best = on;
            }
        }
        return best;
    }

    private static DatePattern datePattern(String text, DueFrequency frequency) {
        if (LOOSE.matcher(text).find()) return null;
        boolean before = BEFORE.matcher(text).find() && !ON_OR_BEFORE.matcher(text).find();
        List<Day> dates = calendarDates(text);
        if (!dates.isEmpty()) return Objects.equals(dates.size(), DATES_A_YEAR.get(frequency)) ? new DatePattern(dates, before) : null;
        // "and" joins several days or duties ("9th, 16th, 23rd and"), which only named dates may do.
        if (AND.matcher(text).find()) return null;
        if (frequency == DueFrequency.QUARTERLY && !AFTER_QUARTER.matcher(text).find()) return null;
        if (frequency == DueFrequency.HALF_YEARLY && !AFTER_HALF.matcher(text).find()) return null;
        if (frequency == DueFrequency.MONTHLY && LONGER_PERIOD.matcher(text).find()) return null;
        List<Integer> months = MONTHS_AFTER.get(frequency);
        Integer day = dayOfMonth(text);
        if (months == null || day == null) return null;
        return new DatePattern(months.stream().map(m -> new Day(m, day)).toList(), before);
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

    private static String capitalise(String s) {
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    private static String firstNonNull(String a, String b, String fallback) {
        return a != null ? a : b != null ? b : fallback;
    }

    private static boolean hasText(String s) {
        return s != null && !s.isEmpty();
    }
}
