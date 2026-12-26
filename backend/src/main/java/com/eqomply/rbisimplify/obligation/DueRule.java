package com.eqomply.rbisimplify.obligation;

import java.time.LocalDate;

/**
 * When an obligation is due, read from the words that state it. {@code text} keeps those words as they were.
 *
 * @param dueOn         a fixed deadline ({@link DueKind#FIXED})
 * @param withinDays    days allowed after an event, when the text counts them in days or weeks
 * @param event         what starts the clock, or the event the duty is tied to
 * @param effectiveFrom when the duty starts, which is not a deadline
 * @param referenceDate an "as on 31 March" date the duty is measured at
 * @param para          the first paragraph the obligation cites
 */
public record DueRule(DueKind kind, DueFrequency frequency, Integer withinDays, String event, LocalDate dueOn,
                      LocalDate effectiveFrom, String referenceDate, String text, String para) {

    public static DueRule fixed(LocalDate on) { return new DueRule(DueKind.FIXED, null, null, null, on, null, null, null, null); }

    public static DueRule recurring(DueFrequency frequency, String event) {
        return new DueRule(DueKind.RECURRING, frequency, null, event, null, null, null, null, null);
    }

    /** A duty that repeats and has a time limit each time, such as a quarterly return due within 15 days. */
    public static DueRule recurringWithin(DueFrequency frequency, Integer withinDays, String event) {
        return new DueRule(DueKind.RECURRING, frequency, withinDays, event, null, null, null, null, null);
    }

    public static DueRule event(Integer withinDays, String event) {
        return new DueRule(DueKind.EVENT, null, withinDays, event, null, null, null, null, null);
    }

    public static DueRule ongoing(LocalDate from) { return new DueRule(DueKind.ONGOING, null, null, null, null, from, null, null, null); }

    public static DueRule takesEffect(LocalDate from) {
        return new DueRule(DueKind.TAKES_EFFECT, null, null, null, null, from, null, null, null);
    }

    public static DueRule undated() { return new DueRule(DueKind.UNDATED, null, null, null, null, null, null, null, null); }

    public DueRule withSource(String text, String para, String referenceDate) {
        return new DueRule(kind, frequency, withinDays, event, dueOn, effectiveFrom, referenceDate, text, para);
    }

    public boolean undatedKind() { return kind == DueKind.UNDATED; }
}
