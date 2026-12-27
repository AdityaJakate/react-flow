package com.eqomply.rbisimplify.match;

import com.eqomply.rbisimplify.applicability.Condition;

/** A rule condition and whose rule it came from. */
public record ScopedCondition(MatchScope scope, Condition condition) {}
