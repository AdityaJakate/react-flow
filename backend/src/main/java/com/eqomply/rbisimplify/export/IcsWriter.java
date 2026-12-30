package com.eqomply.rbisimplify.export;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Writes all-day events as an iCalendar file (RFC 5545): CRLF line ends, TEXT values escaped (backslash, semicolon,
 * comma, line break) and content lines folded at 75 octets without splitting a UTF-8 character. Pure.
 */
public final class IcsWriter {
    private IcsWriter() {}

    /**
     * One all-day event. {@code uid} must be stable across exports so calendars update rather than duplicate.
     * {@code rrule}: an RFC 5545 RRULE value ("FREQ=MONTHLY;BYMONTHDAY=7") for an event that repeats, with {@code on}
     * its first date; null for a single day.
     */
    public record CalendarEvent(String uid, LocalDate on, String summary, String description, String url, String rrule, String status) {
        public CalendarEvent(String uid, LocalDate on, String summary, String description, String url) {
            this(uid, on, summary, description, url, null, null);
        }

        public CalendarEvent(String uid, LocalDate on, String summary, String description, String url, String rrule) {
            this(uid, on, summary, description, url, rrule, null);
        }

        /** The same event marked cancelled (RFC 5545 STATUS:CANCELLED), so a calendar that has it drops it. */
        public static final String CANCELLED = "CANCELLED";
    }

    static final String PRODID = "-//RBI Simplify//Register export//EN";
    private static final int MAX_OCTETS = 75;
    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

    public static String write(String calendarName, Instant stamp, List<CalendarEvent> events) {
        return write(calendarName, null, stamp, events);
    }

    /** With a calendar description (X-WR-CALDESC), such as which lines were left out and why. */
    public static String write(String calendarName, String description, Instant stamp, List<CalendarEvent> events) {
        StringBuilder out = new StringBuilder();
        line(out, "BEGIN:VCALENDAR");
        line(out, "VERSION:2.0");
        line(out, "PRODID:" + PRODID);
        line(out, "CALSCALE:GREGORIAN");
        line(out, "METHOD:PUBLISH");
        line(out, "X-WR-CALNAME:" + escape(calendarName));
        if (description != null && !description.isEmpty()) line(out, "X-WR-CALDESC:" + escape(description));
        for (CalendarEvent e : events) {
            line(out, "BEGIN:VEVENT");
            line(out, "UID:" + e.uid());
            line(out, "DTSTAMP:" + STAMP.format(stamp));
            line(out, "DTSTART;VALUE=DATE:" + DAY.format(e.on()));
            line(out, "DTEND;VALUE=DATE:" + DAY.format(e.on().plusDays(1)));
            if (e.rrule() != null && !e.rrule().isEmpty()) line(out, "RRULE:" + e.rrule());
            if (e.status() != null && !e.status().isEmpty()) line(out, "STATUS:" + e.status());
            line(out, "SUMMARY:" + escape(e.summary()));
            if (e.description() != null && !e.description().isEmpty()) line(out, "DESCRIPTION:" + escape(e.description()));
            if (e.url() != null && !e.url().isEmpty()) line(out, "URL:" + e.url());
            line(out, "TRANSP:TRANSPARENT");
            line(out, "END:VEVENT");
        }
        line(out, "END:VCALENDAR");
        return out.toString();
    }

    /** Control characters other than tab and line breaks, which RFC 5545 does not allow in a TEXT value. */
    private static final java.util.regex.Pattern CONTROLS = java.util.regex.Pattern.compile("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]");

    /** A TEXT value: backslash, semicolon and comma escaped, line breaks as \n, other control characters dropped. */
    static String escape(String text) {
        if (text == null) return "";
        return CONTROLS.matcher(text).replaceAll("").replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
                .replace("\r\n", "\\n").replace("\n", "\\n").replace("\r", "\\n");
    }

    /** Appends one content line, folded: no physical line is longer than 75 octets, continuation lines start with a space. */
    static void line(StringBuilder out, String content) {
        int octets = 0;
        int limit = MAX_OCTETS;
        for (int i = 0; i < content.length(); ) {
            int cp = content.codePointAt(i);
            int size = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
            if (octets + size > limit) {
                out.append("\r\n ");
                octets = 0;
                limit = MAX_OCTETS - 1; // the leading space counts
            }
            out.appendCodePoint(cp);
            octets += size;
            i += Character.charCount(cp);
        }
        out.append("\r\n");
    }
}
