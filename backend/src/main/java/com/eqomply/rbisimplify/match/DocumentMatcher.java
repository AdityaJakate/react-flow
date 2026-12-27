package com.eqomply.rbisimplify.match;

import com.eqomply.rbisimplify.applicability.ApplicabilityEngine;
import com.eqomply.rbisimplify.applicability.Explanation;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.*;

/**
 * Decides applies / partly / not matched for one document. Not matched: its own rule fails (the failing conditions
 * are the reasons). Partly: its rule holds but a chapter's or an obligation's rule fails (the document's conditions,
 * then the failing parts' conditions). Applies: everything holds (the conditions it matched on).
 */
public final class DocumentMatcher {
    private DocumentMatcher() {}

    public static DocumentMatch match(ApplicabilityEngine engine, Map<String, Object> profile, JsonNode documentRule,
                                      Collection<JsonNode> chapterRules, Collection<JsonNode> obligationRules) {
        Explanation own = engine.explain(documentRule, profile);
        Set<ScopedCondition> reasons = new LinkedHashSet<>();
        own.conditions().forEach(c -> reasons.add(new ScopedCondition(MatchScope.DOCUMENT, c)));
        if (!own.matches()) return new DocumentMatch(MatchKind.NOT_MATCHED, List.copyOf(reasons));
        boolean partly = addFailures(engine, profile, chapterRules, MatchScope.CHAPTER, reasons)
                | addFailures(engine, profile, obligationRules, MatchScope.OBLIGATION, reasons);
        return new DocumentMatch(partly ? MatchKind.PARTLY : MatchKind.APPLIES, List.copyOf(reasons));
    }

    /** Adds the failing conditions of the rules that don't match; true if any doesn't. Equal rules are checked once. */
    private static boolean addFailures(ApplicabilityEngine engine, Map<String, Object> profile, Collection<JsonNode> rules,
                                       MatchScope scope, Set<ScopedCondition> out) {
        boolean any = false;
        for (JsonNode rule : new LinkedHashSet<>(rules)) {
            if (engine.matches(rule, profile)) continue;
            any = true;
            engine.explain(rule, profile).conditions().forEach(c -> out.add(new ScopedCondition(scope, c)));
        }
        return any;
    }
}
