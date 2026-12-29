package com.eqomply.rbisimplify.ai;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import java.util.List;

/** What the AI returns for one document. The JSON schema sent to the model is built from these records. */
public record AiResult(
        @JsonPropertyDescription("3 to 6 short sentences in plain English: what this document is, who it covers, what it asks them to do, and from when. Only facts stated in the text. Each sentence cites the paragraphs it comes from.")
        List<SummaryLine> summary,
        @JsonPropertyDescription("For an amendment, notification or circular: one or two sentences on what it changes and in which document. Empty string when the text doesn't say.")
        String whatChanged,
        @JsonPropertyDescription("Things a covered entity must do because of this text, most important first. At most 25. Empty when the text sets no duty.")
        List<Duty> obligations,
        @JsonPropertyDescription("What the text itself says happens if an entity does not comply, such as a penalty under a named section of an Act. Empty when the text says nothing about it.")
        List<Consequence> penalties) {

    /** How the model is asked for a duty type, shared by every request that asks for one. */
    public static final String DUTY_TYPE_HELP = "What kind of duty this is, exactly one of: policy (have or follow a policy, framework or code), "
            + "return (send a return, report or information to RBI or another authority), disclosure (publish or disclose, "
            + "for example on the website or in the annual report), board_approval (needs the Board's approval), "
            + "prohibition (something the entity must not do), records (keep or preserve records), process (anything else).";

    /** How the model is asked who carries a duty out, shared by every request that asks for it. */
    public static final String FUNCTIONS_HELP = "Who in the entity carries the duty out, any of: board, acb (Audit Committee of the Board), "
            + "rmc (Risk Management Committee), alco (Asset Liability Committee), itsc_ciso (IT Strategy Committee or CISO), "
            + "cco (Chief Compliance Officer), principal_officer (Principal Officer for anti-money laundering), "
            + "nodal_officer (nodal or grievance redressal officer), internal_audit, credit (lending and credit), "
            + "ops (customer and branch operations). Only those the text names or clearly means. Empty when none.";

    /** How the model is asked who the text makes do a duty. */
    public static final String BEARER_HELP = "Who the sentence makes do it, exactly one of: entity (the regulated entity, its Board, "
            + "committees or staff), rbi (the Reserve Bank itself), customer (a customer, borrower or depositor), auditor (an "
            + "external or statutory auditor), other_body (the government or another body). Use entity unless the sentence "
            + "plainly names someone else.";

    /** Summary sentences with no citations, as older answers and tests give them. */
    public static List<SummaryLine> uncited(String... texts) {
        return java.util.Arrays.stream(texts).map(t -> new SummaryLine(t, List.of())).toList();
    }

    public record SummaryLine(
            @JsonPropertyDescription("One plain sentence.")
            String text,
            @JsonPropertyDescription("The paragraphs this sentence comes from, written exactly as they appear in the [Para ...] labels. Use Intro for the opening text.")
            List<String> paragraphs) {
        @JsonCreator(mode = JsonCreator.Mode.PROPERTIES)
        public SummaryLine(@JsonProperty("text") String text, @JsonProperty("paragraphs") List<String> paragraphs) {
            this.text = text;
            this.paragraphs = paragraphs;
        }

        /** An answer in the older shape, a plain sentence with no citations. */
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public static SummaryLine of(String text) {
            return new SummaryLine(text, List.of());
        }
    }

    public record Duty(
            @JsonPropertyDescription("The duty as a short instruction, at most 12 words, e.g. 'Report frauds to RBI within 14 days'.")
            String title,
            @JsonPropertyDescription("One or two plain sentences explaining the duty.")
            String plain,
            @JsonPropertyDescription("The paragraph numbers that set this duty, written exactly as they appear in the [Para ...] labels.")
            List<String> paragraphs,
            @JsonPropertyDescription("The deadline or frequency exactly as the text states it, e.g. 'within 14 days', 'every quarter', 'by March 31, 2027'. Empty string when none.")
            String due,
            @JsonPropertyDescription(DUTY_TYPE_HELP)
            String dutyType,
            @JsonPropertyDescription(FUNCTIONS_HELP)
            List<String> functions,
            @JsonPropertyDescription("The one sentence or clause of the first cited paragraph that sets this duty, copied word for word from the text. Empty string when unsure.")
            String quote,
            @JsonPropertyDescription(BEARER_HELP)
            String bearer) {
        /** A duty with no quote of its own. */
        public Duty(String title, String plain, List<String> paragraphs, String due, String dutyType, List<String> functions) {
            this(title, plain, paragraphs, due, dutyType, functions, null, null);
        }

        /** A duty whose bearer is left to the rules (the entity unless its sentence names someone else). */
        public Duty(String title, String plain, List<String> paragraphs, String due, String dutyType, List<String> functions, String quote) {
            this(title, plain, paragraphs, due, dutyType, functions, quote, null);
        }
    }

    public record Consequence(
            @JsonPropertyDescription("The consequence in plain English, naming the section or provision the text names.")
            String text,
            @JsonPropertyDescription("The paragraph numbers that say it, written exactly as they appear in the [Para ...] labels.")
            List<String> paragraphs) {}
}
