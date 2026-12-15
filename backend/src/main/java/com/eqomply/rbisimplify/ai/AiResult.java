package com.eqomply.rbisimplify.ai;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import java.util.List;

/** What the AI returns for one document. The JSON schema sent to the model is built from these records. */
public record AiResult(
        @JsonPropertyDescription("3 to 6 short sentences in plain English: what this document is, who it covers, what it asks them to do, and from when. Only facts stated in the text.")
        List<String> summary,
        @JsonPropertyDescription("For an amendment, notification or circular: one or two sentences on what it changes and in which document. Empty string when the text doesn't say.")
        String whatChanged,
        @JsonPropertyDescription("Things a covered entity must do because of this text, most important first. At most 25. Empty when the text sets no duty.")
        List<Duty> obligations,
        @JsonPropertyDescription("What the text itself says happens if an entity does not comply, such as a penalty under a named section of an Act. Empty when the text says nothing about it.")
        List<Consequence> penalties) {

    public record Duty(
            @JsonPropertyDescription("The duty as a short instruction, at most 12 words, e.g. 'Report frauds to RBI within 14 days'.")
            String title,
            @JsonPropertyDescription("One or two plain sentences explaining the duty.")
            String plain,
            @JsonPropertyDescription("The paragraph numbers that set this duty, written exactly as they appear in the [Para ...] labels.")
            List<String> paragraphs,
            @JsonPropertyDescription("The deadline or frequency exactly as the text states it, e.g. 'within 14 days', 'every quarter', 'by March 31, 2027'. Empty string when none.")
            String due,
            @JsonPropertyDescription("High when missing it has a deadline or a stated penalty, Medium for ongoing duties, Low for record keeping and similar.")
            String priority) {}

    public record Consequence(
            @JsonPropertyDescription("The consequence in plain English, naming the section or provision the text names.")
            String text,
            @JsonPropertyDescription("The paragraph numbers that say it, written exactly as they appear in the [Para ...] labels.")
            List<String> paragraphs) {}
}
