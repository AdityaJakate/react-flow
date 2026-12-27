package com.eqomply.rbisimplify.applicability;

import java.util.List;

/**
 * Whether a rule matched a profile, and the conditions that decided it: the ones that held when it matched,
 * the ones that failed when it did not.
 */
public record Explanation(boolean matches, List<Condition> conditions) {
    public static final Explanation EVERYONE = new Explanation(true, List.of());
}
