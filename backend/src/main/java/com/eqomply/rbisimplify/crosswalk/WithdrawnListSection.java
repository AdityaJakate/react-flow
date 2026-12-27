package com.eqomply.rbisimplify.crosswalk;

import java.util.Locale;
import java.util.Optional;

/** The three sections of RBI's list of withdrawn circulars, with the name stored in circular_crosswalk.withdrawn_list_section. */
public enum WithdrawnListSection {
    RRA_2_0("RRA 2.0"),
    REGULATION("Department of Regulation"),
    SUPERVISION("Department of Supervision");

    private final String stored;

    WithdrawnListSection(String stored) { this.stored = stored; }

    public String stored() { return stored; }

    /** The section a heading such as "Circulars Withdrawn by the Department of Supervision" names, if it names one. */
    public static Optional<WithdrawnListSection> fromHeading(String heading) {
        if (heading == null) return Optional.empty();
        String h = heading.toLowerCase(Locale.ROOT);
        if (!h.contains("withdrawn")) return Optional.empty();
        if (h.contains("rra")) return Optional.of(RRA_2_0);
        if (h.contains("regulation")) return Optional.of(REGULATION);
        if (h.contains("supervision")) return Optional.of(SUPERVISION);
        return Optional.empty();
    }
}
