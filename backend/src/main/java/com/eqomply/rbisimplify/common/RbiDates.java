package com.eqomply.rbisimplify.common;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Month;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the dates RBI's pages and this app's data are written in: "1 Jan 2027", "April 1, 2027", "2026-07-01". */
public final class RbiDates {
    private RbiDates() {}

    private static final String MONTH = "(january|february|march|april|may|june|july|august|september|october|november|december"
            + "|jan|feb|mar|apr|jun|jul|aug|sept|sep|oct|nov|dec)\\.?";
    private static final Pattern DAY_MONTH_YEAR = Pattern.compile("\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+" + MONTH + ",?\\s+(\\d{4})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern MONTH_DAY_YEAR = Pattern.compile("\\b" + MONTH + "\\s+(\\d{1,2})(?:st|nd|rd|th)?,?\\s+(\\d{4})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ISO = Pattern.compile("\\b(\\d{4})-(\\d{2})-(\\d{2})\\b");
    private static final Pattern UPDATED_AS_ON = Pattern.compile("updated as on\\s+(.+)$", Pattern.CASE_INSENSITIVE);

    /** A date found in the text, as a match with where it starts and ends. */
    public record Found(LocalDate date, int start, int end) {}

    /** The first date written anywhere in the text. */
    public static Optional<Found> find(String text) {
        if (text == null || text.isBlank()) return Optional.empty();
        Found best = null;
        for (Found f : new Found[]{iso(text), monthFirst(text), dayFirst(text)}) {
            if (f != null && (best == null || f.start() < best.start())) best = f;
        }
        return Optional.ofNullable(best);
    }

    public static Optional<LocalDate> firstDate(String text) {
        return find(text).map(Found::date);
    }

    /** The text is a date and nothing else. */
    public static Optional<LocalDate> exactDate(String text) {
        if (text == null) return Optional.empty();
        String t = text.strip();
        return find(t).filter(f -> f.start() == 0 && f.end() == t.length()).map(Found::date);
    }

    /**
     * When a document comes into force: the date its effective text gives, else its issue date. Drafts never are.
     * "Repealed 28 Nov 2025" or "Not binding" are not effective dates.
     */
    public static LocalDate effectiveOn(String docType, String effectiveText, LocalDate issuedOn) {
        if ("Draft".equals(docType)) return null;
        return exactDate(effectiveText).orElse(issuedOn);
    }

    /** RBI's "Updated as on October 01, 2026", read from the updated-as-on line or else from the status note. */
    public static LocalDate updatedAsOn(String updatedAsOn, String status) {
        return afterUpdatedAsOn(updatedAsOn).or(() -> afterUpdatedAsOn(status)).orElse(null);
    }

    private static Optional<LocalDate> afterUpdatedAsOn(String text) {
        if (text == null) return Optional.empty();
        Matcher m = UPDATED_AS_ON.matcher(text);
        return m.find() ? exactDate(m.group(1)) : Optional.empty();
    }

    private static Found iso(String t) {
        Matcher m = ISO.matcher(t);
        while (m.find()) {
            LocalDate d = date(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
            if (d != null) return new Found(d, m.start(), m.end());
        }
        return null;
    }

    private static Found monthFirst(String t) {
        Matcher m = MONTH_DAY_YEAR.matcher(t);
        while (m.find()) {
            LocalDate d = date(Integer.parseInt(m.group(3)), month(m.group(1)), Integer.parseInt(m.group(2)));
            if (d != null) return new Found(d, m.start(), m.end());
        }
        return null;
    }

    private static Found dayFirst(String t) {
        Matcher m = DAY_MONTH_YEAR.matcher(t);
        while (m.find()) {
            LocalDate d = date(Integer.parseInt(m.group(3)), month(m.group(2)), Integer.parseInt(m.group(1)));
            if (d != null) return new Found(d, m.start(), m.end());
        }
        return null;
    }

    private static int month(String name) {
        String n = name.toLowerCase(Locale.ROOT).replace(".", "");
        for (Month m : Month.values()) if (m.name().toLowerCase(Locale.ROOT).startsWith(n.substring(0, 3))) return m.getValue();
        throw new IllegalArgumentException(name);
    }

    private static LocalDate date(int y, int m, int d) {
        try { return LocalDate.of(y, m, d); } catch (DateTimeException e) { return null; }
    }
}
