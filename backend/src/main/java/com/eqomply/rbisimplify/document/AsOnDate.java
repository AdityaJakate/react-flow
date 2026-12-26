package com.eqomply.rbisimplify.document;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** Reads the {@code asOn} query value of a document's detail. Pure. */
public final class AsOnDate {
    private AsOnDate() {}

    static final LocalDate EARLIEST = LocalDate.of(1900, 1, 1);
    static final LocalDate LATEST = LocalDate.of(2100, 12, 31);
    static final String MESSAGE = "asOn must be a date such as 2026-03-31.";

    /** Null or blank means today (returns null). @throws IllegalArgumentException for anything but a day from 1900 to 2100 (a 400) */
    public static LocalDate parse(String value) {
        if (value == null || value.isBlank()) return null;
        LocalDate day;
        try {
            day = LocalDate.parse(value.strip());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(MESSAGE);
        }
        if (day.isBefore(EARLIEST) || day.isAfter(LATEST)) throw new IllegalArgumentException(MESSAGE);
        return day;
    }
}
