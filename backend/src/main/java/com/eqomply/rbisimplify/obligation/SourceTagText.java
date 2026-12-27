package com.eqomply.rbisimplify.obligation;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * A source tag in words, as the frontend's {@code sourceTagText} says it: "RBI text", "AI, not checked",
 * "Reviewed by asha on 20 Dec 2026" or "Our mapping". A reviewer is shown by the part of their login before any "@",
 * never a whole email address. Pure.
 */
public final class SourceTagText {
    private SourceTagText() {}

    public static String of(SourceTag tag, ZoneId zone) {
        return switch (tag.kind()) {
            case RBI_TEXT -> "RBI text";
            case AI_UNCHECKED -> "AI, not checked";
            case OUR_MAPPING -> "Our mapping";
            case REVIEWED -> {
                String who = tag.reviewedBy() == null || tag.reviewedBy().isBlank() ? "an editor" : displayName(tag.reviewedBy());
                yield tag.reviewedAt() == null ? "Reviewed by " + who
                        : "Reviewed by " + who + " on " + DueText.date(LocalDate.ofInstant(tag.reviewedAt(), zone));
            }
        };
    }

    static String displayName(String who) {
        int at = who.indexOf('@');
        return at < 0 ? who : who.substring(0, at);
    }
}
