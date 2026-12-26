package com.eqomply.rbisimplify.activity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class ActivityDtos {
    private ActivityDtos() {}

    /** One click. firstToday is the browser's own yes or no; the API never learns who it was. */
    public record ActivityRequest(@NotNull ActivityAction action,
                                  @NotBlank @Size(max = 60) String documentCode,
                                  @Pattern(regexp = "full|summary|obligations|penalties|linked|compare") String tab,
                                  boolean firstToday) {}

    public record DocumentClicks(String documentCode, String title, String type, long people, long opens, long rbiClicks) {}

    public record TabClicks(String tab, long clicks) {}

    public record ActivityReport(List<DocumentClicks> documents, List<TabClicks> tabs) {}
}
