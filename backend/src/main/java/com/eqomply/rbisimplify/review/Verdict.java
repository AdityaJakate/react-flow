package com.eqomply.rbisimplify.review;

import java.util.Arrays;

/** What an editor decided about a duty. Each is one row of its review record; none is ever changed or deleted. */
public enum Verdict {
    ACCEPT("accept", false), EDIT("edit", true), REJECT("reject", true), SPLIT("split", true), MERGE("merge", true),
    ADD("add", false), TAKE_BACK("take_back", false), SECOND_CHECK_PASS("second_check_pass", false),
    SECOND_CHECK_FAIL("second_check_fail", true),
    /** Written by the system, never by an editor: RBI's text changed, so a checked duty went back to "to check". */
    REOPEN("reopen", true),
    /** An editor confirmed, or turned down, a sentence of RBI's that narrows who the duty covers (POST .../carve-out). */
    CARVE_OUT_CONFIRM("carve_out_confirm", false), CARVE_OUT_REJECT("carve_out_reject", false);

    public final String value;
    /** A reason code is required. */
    public final boolean needsReason;

    Verdict(String value, boolean needsReason) { this.value = value; this.needsReason = needsReason; }

    /** @throws IllegalArgumentException for an unknown verdict (a 400) */
    public static Verdict of(String value) {
        for (Verdict v : values()) if (v.value.equals(value)) return v;
        throw new IllegalArgumentException("verdict must be one of " + String.join(", ", Arrays.stream(values()).map(v -> v.value).toList())
                + ", not \"" + value + "\".");
    }
}
