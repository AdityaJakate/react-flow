package com.eqomply.rbisimplify.match;

import com.eqomply.rbisimplify.applicability.ApplicabilityEngine;
import com.eqomply.rbisimplify.applicability.Explanation;
import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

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

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(65)
    public static final class Description extends PartDescription {
        public Description() {
            super("document-matcher", "Applies, partly or not",
                    "The reader pages that list documents for a profile.",
                    List.of(
                            "Not matched: the document's own rule fails, and the conditions that failed are the reasons.",
                            "Partly: the document's rule holds, but a chapter's or a duty's rule fails.",
                            "Applies: every rule holds, and the conditions it matched on are the reasons."),
                    List.of(
                            "\"Partly\" says that some chapter or duty doesn't cover you, not how much of the document does."));
        }
    }
}
