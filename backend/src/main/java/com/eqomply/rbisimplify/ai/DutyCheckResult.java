package com.eqomply.rbisimplify.ai;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/**
 * What the AI checker answers about one duty and the exact sentence it cites ({@link AiCheckService}). The JSON schema
 * sent to the model is built from this record. The answer never sets a label.
 */
public record DutyCheckResult(
        @JsonPropertyDescription("Exactly one of: supports (the sentence says everything the duty says: who, what, when, numbers and "
                + "conditions), partly (the duty adds, drops or changes something the sentence says, such as a number, a date, a "
                + "condition, who it covers, or must against may), does_not_support (the sentence does not set this duty).")
        String verdict,
        @JsonPropertyDescription("One short plain sentence saying why, naming what differs when the answer is partly or does_not_support.")
        String reason) {}
