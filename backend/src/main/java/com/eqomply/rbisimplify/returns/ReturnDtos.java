package com.eqomply.rbisimplify.returns;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** The JSON of GET /api/returns (see /home/claude/work/pr4b-api-shapes.md). */
public final class ReturnDtos {
    private ReturnDtos() {}

    public record Duty(String code, String title, String documentCode, String documentTitle, String para) {}

    /**
     * When a return is due, as an editor checked it against the paragraph that says so. {@code kind}, {@code frequency}:
     * database spellings as for duties. {@code words}: the site's due words. {@code wordingInText}: the wording was found
     * in RBI's stored text of that paragraph (null when the text is not stored). {@code inCalendar}: in returns.ics.
     */
    public record Due(String kind, String frequency, Integer withinDays, String event, LocalDate dueOn, String referenceDate,
                      String text, String para, String documentCode, String documentTitle, String words, LocalDate nextDueOn,
                      Boolean wordingInText, boolean inCalendar, String checkedBy, Instant checkedAt) {}

    /** {@code due}: null (left out) until an editor checks when it is due: "Check the paragraph". */
    public record ReturnRow(long id, String sno, String code, String name, String frequency, String department, String filer,
                            String mode, String entityGroup, String footnote, List<String> entityTypes,
                            String sourceUrl, LocalDate readOn, List<Duty> duties, Due due) {}

    public record Source(String url, LocalDate readOn, int rows) {}

    /** {@code checked}: rows with a checked due rule. */
    public record Result(String entityType, int total, int linkedDuties, List<ReturnRow> rows, List<Source> sources, String note,
                         int checked) {}
}
