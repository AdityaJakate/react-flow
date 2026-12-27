package com.eqomply.rbisimplify.penalty;

import com.eqomply.rbisimplify.document.Dtos.PenaltyNote;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** The JSON of GET /api/penalties (see /home/claude/work/pr5a-api-shapes.md). */
public final class PenaltyDtos {
    private PenaltyDtos() {}

    /** A statutory section RBI fines a group under, read in the Act's words (only checked rows are ever built). */
    public record Power(String act, String section, String label, String sourceUrl, LocalDate readOn) {}

    public record Group(String code, String label, List<String> entityTypes, int count, List<Power> powers) {}

    /** {@code kind}: "document" (key doc:code) or "duty_type" (key duty:type). */
    public record Theme(String key, String label, String kind, int count) {}

    public record ThemeRef(String key, String label) {}

    /** The penalty as /api/view gives it, with our mapping of its entity group and themes, and "What the text says". */
    public record Row(String code, LocalDate orderDate, LocalDate pressDate, String pressUrl, String entityName,
                      BigDecimal amountLakh, String finding, String documentCode, String documentTitle, String para,
                      String ruleNote, List<String> steps, String entityGroup, String entityGroupLabel,
                      List<ThemeRef> themes, String paraTag, List<PenaltyNote> textSays) {}

    public record Result(String entityGroup, String theme, int total, int shown, String sampleNote, boolean tooFewForTrend,
                         List<Power> powers, List<Group> groups, List<Theme> themes, List<Row> rows, String mappingNote) {}
}
