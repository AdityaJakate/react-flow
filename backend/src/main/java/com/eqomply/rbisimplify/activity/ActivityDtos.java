package com.eqomply.rbisimplify.activity;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class ActivityDtos {
    private ActivityDtos() {}

    /**
     * One click. firstToday is the browser's own yes or no; the API never learns who it was. entityType is the entity
     * type the visitor picked in their own browser, if any; it is kept only as part of a daily total (decision 0006).
     */
    public record ActivityRequest(@NotNull ActivityAction action,
                                  @NotBlank @Size(max = 60) String documentCode,
                                  @Pattern(regexp = "full|summary|obligations|penalties|linked|compare") String tab,
                                  boolean firstToday,
                                  @Size(max = 30) String entityType) {
        /** A click from a visitor who hasn't picked an entity type. */
        public ActivityRequest(ActivityAction action, String documentCode, String tab, boolean firstToday) {
            this(action, documentCode, tab, firstToday, null);
        }
    }

    public record DocumentClicks(String documentCode, String title, String type, long people, long opens, long rbiClicks) {}

    public record TabClicks(String tab, long clicks) {}

    public record ActivityReport(List<DocumentClicks> documents, List<TabClicks> tabs) {}

    /**
     * One entity type's totals. Each list lines up with {@link EntityTypeClicks#periods()}. entityType is null for
     * visitors who haven't picked one.
     */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record EntityTypeRow(String entityType, String name, List<Long> people, List<Long> opens, List<Long> rbiClicks) {}

    /** Totals per entity type over several periods at once, in days; 0 is all time. */
    public record EntityTypeClicks(List<Integer> periods, List<EntityTypeRow> rows) {}
}
