package com.eqomply.rbisimplify.applicability;

import java.util.List;

/**
 * One leaf of a rule, as evaluated against a profile: {@code attr} compared by {@code op} with {@code values}.
 * {@code negated} is true when the leaf sits under an odd number of "not"s; {@code met} already accounts for it.
 */
public record Condition(String attr, Op op, List<String> values, boolean negated, boolean met) {
    public enum Op { IS, IN, NOT_IN, HAS }

    Condition flipped() {
        return new Condition(attr, op, values, !negated, !met);
    }
}
