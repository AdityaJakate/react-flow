package com.eqomply.rbisimplify.golden;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * One hand-checked document: the duties RBI's text sets and the sentences that look like duties but are not, as a
 * labeller wrote them (format in docs/decisions/0008-hand-checked-set-and-ai-run-record.md). {@code complete} false means part of RBI's
 * text could not be read, listed in {@code gaps}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GoldenFile(String document, String title, String sourceUrl, String fetchedAt, String labelledBy, Boolean complete,
                         List<String> gaps, List<GoldDuty> duties, List<NotDuty> notDuties, String notes) {
    public GoldenFile {
        gaps = gaps == null ? List.of() : List.copyOf(gaps);
        duties = duties == null ? List.of() : List.copyOf(duties);
        notDuties = notDuties == null ? List.of() : List.copyOf(notDuties);
    }

    /** True unless the file says part of RBI's text was not read. */
    public boolean isComplete() { return !Boolean.FALSE.equals(complete); }

    /**
     * One duty as labelled. {@code sentence} is RBI's words; " ... " marks words left out, and each piece must then be
     * found in order. {@code chapter} is null when the document has no chapters.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GoldDuty(String id, String chapter, String para, String clause, String sentence, String mustDo, String bearer,
                           String due, String dutyType, List<String> conditions, List<String> meaningWords, String risk) {
        public GoldDuty {
            conditions = conditions == null ? List.of() : conditions.stream().filter(c -> c != null && !c.isBlank()).toList();
            meaningWords = meaningWords == null ? List.of() : List.copyOf(meaningWords);
        }

        /** The sentence leaves words out (" ... "), so it can't be compared word for word as a whole. */
        public boolean fragment() { return GoldenText.isFragment(sentence); }
    }

    /** A sentence that reads like a duty but is not one, and why. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record NotDuty(String chapter, String para, String sentence, String reason) {}
}
