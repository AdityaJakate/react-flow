package com.eqomply.rbisimplify.common;

import com.eqomply.rbisimplify.obligation.DueText;

import java.time.LocalDate;

/** The line every page, export and email carries, in the frontend's words (components/IndependenceLine.tsx). Pure. */
public final class IndependenceLine {
    private IndependenceLine() {}

    /** "Independent site, not affiliated with RBI. RBI text read on 22 Dec 2026. Always check RBI's own page before acting." */
    public static String text(LocalDate readOn) {
        String read = readOn == null ? "" : "RBI text read on " + DueText.date(readOn) + ". ";
        return "Independent site, not affiliated with RBI. " + read + "Always check RBI's own page before acting.";
    }
}
