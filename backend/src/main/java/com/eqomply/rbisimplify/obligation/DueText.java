package com.eqomply.rbisimplify.obligation;

import java.time.LocalDate;
import java.util.*;

/**
 * When a duty is due, in the same plain words as the frontend's {@code dueText} (frontend/src/api/format.ts), so an
 * export or an email says what the site says: "Due 31 Mar 2027", "Every quarter, by the 15th", "Within 14 days of
 * classification", "Undated: check para 12". Also the next exact date of a duty, when its wording gives one. Pure:
 * every method takes today's date. Keep it in step with format.ts (DueTextTest holds the shared cases).
 */
public final class DueText {
    private DueText() {}

    private static final String[] MONTHS = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};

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

    /**
     * The next date a repeating duty falls due, on or after today (or its start), when its wording dates it exactly
     * (see {@link DueSchedule}): one named day of the month ("by the 7th", "By the 15th of the month after each
     * quarter") or its calendar dates ("By September 30 each year"). Null for anything looser ("within 7 working days").
     */
    public static LocalDate nextDueOn(DueRule r, LocalDate today) {
        return DueSchedule.of(r).map(s -> s.next(r.effectiveFrom() != null && r.effectiveFrom().isAfter(today)
                ? r.effectiveFrom() : today)).orElse(null);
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
