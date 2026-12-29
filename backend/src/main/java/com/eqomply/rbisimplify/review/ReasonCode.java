package com.eqomply.rbisimplify.review;

import java.util.Arrays;
import java.util.List;

/** Why an editor edited, split, merged or rejected a duty, or why a second check or audit failed. */
public enum ReasonCode {
    CONDITION_LEFT_OUT("condition_left_out", "A condition was left out"),
    WRONG_DATE_OR_NUMBER("wrong_date_or_number", "Wrong date or number"),
    WRONG_PARAGRAPH("wrong_paragraph", "Wrong paragraph"),
    NOT_ENTITY_DUTY("not_entity_duty", "Not the entity's duty"),
    WITHDRAWN_RULE("withdrawn_rule", "The rule is withdrawn"),
    TWO_DUTIES_IN_ONE("two_duties_in_one", "Two duties in one"),
    WORDING_UNCLEAR("wording_unclear", "Wording unclear"),
    OTHER("other", "Other"),
    /** Written by the system, never offered to editors: a new reading of RBI's page changed the duty's text. */
    RBI_TEXT_CHANGED("rbi_text_changed", "RBI's text changed", true),
    /** Written by the system, never offered to editors: an amendment changed the duty's text. */
    AMENDMENT_APPLIED("amendment_applied", "An amendment changed RBI's text", true),
    /** Written by the system, never offered to editors: RBI changed the definition of a term the duty uses. */
    DEFINITION_CHANGED("definition_changed", "A definition it uses changed", true);

    public final String code;
    public final String label;
    /** The system writes it when RBI's text changes; an editor can't choose it. */
    public final boolean system;

    ReasonCode(String code, String label) { this(code, label, false); }

    ReasonCode(String code, String label, boolean system) { this.code = code; this.label = label; this.system = system; }

    /** "Other" needs a note saying what. */
    public boolean needsNote() { return this == OTHER; }

    /** As the review screen's select lists it. */
    public record View(String code, String label, boolean needsNote) {}

    public static List<View> views() {
        return Arrays.stream(values()).filter(r -> !r.system).map(r -> new View(r.code, r.label, r.needsNote())).toList();
    }

    /** @throws IllegalArgumentException naming the codes, for an unknown one */
    public static ReasonCode of(String code) {
        for (ReasonCode r : values()) if (!r.system && r.code.equals(code)) return r;
        throw new IllegalArgumentException("reasonCode must be one of " + String.join(", ", Arrays.stream(values()).filter(r -> !r.system).map(r -> r.code).toList())
                + ", not \"" + code + "\".");
    }

    /** The label of a stored code, or the code itself when it isn't one. */
    public static String labelOf(String code) {
        if (code == null) return null;
        for (ReasonCode r : values()) if (r.code.equals(code)) return r.label;
        return code;
    }
}
