package com.eqomply.rbisimplify.match;

import java.util.List;

/** The verdict for one document and the conditions behind it, each listed once. */
public record DocumentMatch(MatchKind kind, List<ScopedCondition> conditions) {
    public boolean applies() { return kind.applies(); }
}
