package com.eqomply.rbisimplify.obligation;

import java.time.Instant;

/**
 * Where an obligation's words come from, as readers see it. {@code reviewedBy} null on a reviewed obligation means
 * "an editor".
 */
public record SourceTag(Kind kind, String reviewedBy, Instant reviewedAt) {
    public enum Kind { RBI_TEXT, AI_UNCHECKED, REVIEWED, OUR_MAPPING }

    /** Our mapping, then reviewed, then AI not checked; what an editor wrote and nobody marked is RBI's text. */
    public static SourceTag of(Obligation o) {
        if (o.mapping) return new SourceTag(Kind.OUR_MAPPING, null, null);
        if (o.reviewState == ReviewState.REVIEWED) return new SourceTag(Kind.REVIEWED, o.reviewedBy, o.reviewedAt);
        if (Obligation.SOURCE_AI.equals(o.source)) return new SourceTag(Kind.AI_UNCHECKED, null, null);
        return new SourceTag(Kind.RBI_TEXT, null, null);
    }
}
