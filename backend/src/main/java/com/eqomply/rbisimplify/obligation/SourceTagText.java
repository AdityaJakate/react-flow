package com.eqomply.rbisimplify.obligation;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * A source tag in words, as the frontend's {@code sourceTagText} says it: "RBI text", "AI draft · not checked",
 * "Passed automatic checks · not read by a person", "Checked by an editor · 12 Dec 2026 · para 5.2(b)" or "Our
 * mapping". Missing parts of the editor's line are left out. Never "Verified", "Approved" or "Compliant". Pure.
 */
public final class SourceTagText {
    private SourceTagText() {}

    public static final String AI_UNCHECKED = "AI draft · not checked";
    public static final String AUTO_CHECKED = "Passed automatic checks · not read by a person";
    public static final String REVIEWED = "Checked by an editor";

    public static String of(SourceTag tag, ZoneId zone) {
        return switch (tag.kind()) {
            case RBI_TEXT -> "RBI text";
            case AI_UNCHECKED -> AI_UNCHECKED;
            case AUTO_CHECKED -> AUTO_CHECKED;
            case OUR_MAPPING -> "Our mapping";
            case REVIEWED -> {
                StringBuilder b = new StringBuilder(REVIEWED);
                if (tag.reviewedAt() != null) b.append(" · ").append(DueText.date(LocalDate.ofInstant(tag.reviewedAt(), zone)));
                if (tag.address() != null && !tag.address().isBlank()) b.append(" · ").append(lowerPara(tag.address().strip()));
                yield b.toString();
            }
        };
    }

    /** "Para 5.2(b)" reads "para 5.2(b)" inside the line; "Ch IV, 2" stays as it is. */
    static String lowerPara(String address) {
        return address.startsWith("Para ") ? "para " + address.substring(5) : address;
    }
}
