package com.eqomply.rbisimplify.ai;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import java.util.List;

/**
 * What the AI returns for one document's duties in the due and duty type pass ({@link AiDutyPassService}). The JSON
 * schema sent to the model is built from these records. Nothing here is trusted as it comes: the due wording must be
 * found in RBI's text and the sorting must use known values.
 */
public record DutyPassResult(
        @JsonPropertyDescription("One entry for each duty you were given, with its code exactly as given.")
        List<Item> duties) {

    public record Item(
            @JsonPropertyDescription("The duty's code, exactly as given in the list of duties.")
            String code,
            @JsonPropertyDescription("The words in the cited paragraphs that say when the duty is due or how often, copied exactly "
                    + "as they appear in the text, for example 'within 14 days from the date of detection' or 'at quarterly intervals'. "
                    + "Copy, never reword or summarise. Empty string when the text gives no timing for this duty.")
            String dueWording,
            @JsonPropertyDescription(AiResult.DUTY_TYPE_HELP)
            String dutyType,
            @JsonPropertyDescription(AiResult.FUNCTIONS_HELP)
            List<String> functions) {}
}
