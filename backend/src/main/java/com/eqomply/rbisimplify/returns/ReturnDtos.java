package com.eqomply.rbisimplify.returns;

import java.time.LocalDate;
import java.util.List;

/** The JSON of GET /api/returns (see /home/claude/work/pr4b-api-shapes.md). */
public final class ReturnDtos {
    private ReturnDtos() {}

    public record Duty(String code, String title, String documentCode, String documentTitle, String para) {}

    public record ReturnRow(long id, String sno, String code, String name, String frequency, String department, String filer,
                            String mode, String entityGroup, String footnote, List<String> entityTypes,
                            String sourceUrl, LocalDate readOn, List<Duty> duties) {}

    public record Source(String url, LocalDate readOn, int rows) {}

    public record Result(String entityType, int total, int linkedDuties, List<ReturnRow> rows, List<Source> sources, String note) {}
}
