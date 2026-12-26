package com.eqomply.rbisimplify.penalty;

import java.util.regex.Pattern;

/**
 * What an AI penalty note says. Many notes only name the sections a document is issued under ("These directions are
 * issued under Section 35A of the Banking Regulation Act ..."): those are powers to make directions, not the section a
 * penalty is imposed under, so the site shows them as "What the text says" and never as the penalty section. Pure.
 */
public enum PenaltyNoteKind {
    DIRECTION_POWER("direction_power"), CONSEQUENCE("consequence");

    private final String value;

    PenaltyNoteKind(String value) { this.value = value; }

    public String value() { return value; }

    /** "issued under Section …", "issues these Directions under Sections …", "is issued under the provisions of …". */
    private static final Pattern ISSUED_UNDER = Pattern.compile(
            "\\bissue[sd]?\\b[^.;]*?\\bunder\\s+(?:the\\s+provisions\\s+of\\s+)?(?:sections?|rules?)\\b", Pattern.CASE_INSENSITIVE);

    public static PenaltyNoteKind of(String text) {
        return text != null && ISSUED_UNDER.matcher(text).find() ? DIRECTION_POWER : CONSEQUENCE;
    }
}
