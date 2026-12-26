package com.eqomply.rbisimplify.crosswalk;

import com.eqomply.rbisimplify.document.DocumentStatus;

import java.time.LocalDate;
import java.util.List;

/** The JSON of GET /api/crosswalk (see /home/claude/work/pr4b-api-shapes.md). */
public final class CrosswalkDtos {
    private CrosswalkDtos() {}

    public record Destination(String code, String type, String title, String refNo, LocalDate issuedOn,
                              String status, DocumentStatus statusKind, boolean live) {}

    /** {@code oldDepartment}: the department RBI's withdrawn list names for the circular (its RRA 2.0 section only). */
    public record Row(long id, String oldRefNo, LocalDate oldDate, String oldTitle, String source, String sourceLabel,
                      String sourceUrl, LocalDate readOn, Destination to, String toPara,
                      boolean onWithdrawnList, String withdrawnListSection, String oldDepartment) {}

    public record SourceSummary(String source, String sourceLabel, int rows, String url, LocalDate readOn) {}

    public record Result(String q, int total, int limit, List<Row> rows, List<SourceSummary> sources) {}
}
