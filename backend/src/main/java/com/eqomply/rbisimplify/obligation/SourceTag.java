package com.eqomply.rbisimplify.obligation;

import java.time.Instant;

/**
 * Where an obligation's words come from, as readers see it. {@code reviewedBy} null on a reviewed obligation means
 * "an editor"; {@code address} is the clause an editor's check covers ("Para 5.2(b)"), null when unknown.
 */
public record SourceTag(Kind kind, String reviewedBy, Instant reviewedAt, String address) {
    /**
     * RBI_TEXT: an editor's own line of RBI's words. AI_UNCHECKED: an AI draft no check has passed. AUTO_CHECKED: an AI
     * line that passed every automatic check but no person has read. REVIEWED: checked by an editor. OUR_MAPPING: ours.
     */
    public enum Kind { RBI_TEXT, AI_UNCHECKED, AUTO_CHECKED, REVIEWED, OUR_MAPPING }

    public SourceTag(Kind kind, String reviewedBy, Instant reviewedAt) {
        this(kind, reviewedBy, reviewedAt, null);
    }

    /** Our mapping, then reviewed, then AI passing its checks, then AI not checked; what an editor wrote and nobody marked is RBI's text. */
    public static SourceTag of(Obligation o) {
        if (o.mapping) return new SourceTag(Kind.OUR_MAPPING, null, null);
        if (o.reviewState == ReviewState.REVIEWED) return new SourceTag(Kind.REVIEWED, o.reviewedBy, o.reviewedAt, addressOf(o));
        if (Obligation.SOURCE_AI.equals(o.source)) return new SourceTag(o.autoChecked() ? Kind.AUTO_CHECKED : Kind.AI_UNCHECKED, null, null);
        return new SourceTag(Kind.RBI_TEXT, null, null);
    }

    /** The stored address, else "Para " and the citation. */
    static String addressOf(Obligation o) {
        if (o.address != null && !o.address.isBlank()) return o.address;
        return o.para == null || o.para.isBlank() ? null : "Para " + o.para.strip();
    }
}
