package com.eqomply.rbisimplify.applicability;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Rules are JSON trees:
 * <pre>
 * {"all": [rule, ...]}          every rule matches
 * {"any": [rule, ...]}          at least one rule matches
 * {"not": rule}                 the rule does not match
 * {"attr": "layer", "is": "Middle Layer"}
 * {"attr": "layer", "in": ["Middle Layer", "Upper Layer"]}
 * {"attr": "nbfcType", "notIn": ["NOFHC"]}
 * {"attr": "activities", "has": "securitisation"}   for list attributes
 * </pre>
 * A missing or null rule matches every profile.
 */
@Component
public class JsonRuleEngine implements ApplicabilityEngine {

    @Override
    public boolean matches(JsonNode rule, Map<String, Object> profile) {
        if (rule == null || rule.isNull() || rule.isMissingNode()) return true;
        if (rule.has("all")) {
            for (JsonNode r : rule.get("all")) if (!matches(r, profile)) return false;
            return true;
        }
        if (rule.has("any")) {
            for (JsonNode r : rule.get("any")) if (matches(r, profile)) return true;
            return false;
        }
        if (rule.has("not")) return !matches(rule.get("not"), profile);
        if (rule.has("attr")) return leaf(rule, profile.get(rule.get("attr").asText()));
        throw new IllegalArgumentException("Unknown rule: " + rule);
    }

    @Override
    public Explanation explain(JsonNode rule, Map<String, Object> profile) {
        if (rule == null || rule.isNull() || rule.isMissingNode()) return Explanation.EVERYONE;
        if (rule.has("all")) {
            List<Explanation> parts = explainEach(rule.get("all"), profile);
            boolean all = parts.stream().allMatch(Explanation::matches);
            return new Explanation(all, conditions(parts.stream().filter(e -> e.matches() == all).toList()));
        }
        if (rule.has("any")) {
            List<Explanation> parts = explainEach(rule.get("any"), profile);
            return parts.stream().filter(Explanation::matches).findFirst()
                    .orElseGet(() -> new Explanation(false, conditions(parts)));
        }
        if (rule.has("not")) {
            Explanation inner = explain(rule.get("not"), profile);
            return new Explanation(!inner.matches(), inner.conditions().stream().map(Condition::flipped).toList());
        }
        if (rule.has("attr")) {
            Condition c = condition(rule, profile.get(rule.get("attr").asText()));
            return new Explanation(c.met(), List.of(c));
        }
        throw new IllegalArgumentException("Unknown rule: " + rule);
    }

    @Override
    public Set<String> attributes(JsonNode rule) {
        Set<String> out = new LinkedHashSet<>();
        collectAttributes(rule, out);
        return out;
    }

    private static void collectAttributes(JsonNode rule, Set<String> out) {
        if (rule == null || !rule.isContainerNode()) return;
        if (rule.has("attr")) out.add(rule.get("attr").asText());
        for (JsonNode child : rule.isArray() ? rule : List.of(rule.path("all"), rule.path("any"), rule.path("not")))
            collectAttributes(child, out);
    }

    private List<Explanation> explainEach(JsonNode rules, Map<String, Object> profile) {
        List<Explanation> out = new ArrayList<>();
        for (JsonNode r : rules) out.add(explain(r, profile));
        return out;
    }

    private static List<Condition> conditions(List<Explanation> parts) {
        return parts.stream().flatMap(e -> e.conditions().stream()).toList();
    }

    private Condition condition(JsonNode rule, Object value) {
        boolean met = leaf(rule, value);
        String attr = rule.get("attr").asText();
        if (rule.has("is")) return new Condition(attr, Condition.Op.IS, List.of(rule.get("is").asText()), false, met);
        if (rule.has("in")) return new Condition(attr, Condition.Op.IN, texts(rule.get("in")), false, met);
        if (rule.has("notIn")) return new Condition(attr, Condition.Op.NOT_IN, texts(rule.get("notIn")), false, met);
        return new Condition(attr, Condition.Op.HAS, List.of(rule.get("has").asText()), false, met);
    }

    private static List<String> texts(JsonNode list) {
        List<String> out = new ArrayList<>();
        list.forEach(v -> out.add(v.asText()));
        return out;
    }

    private boolean leaf(JsonNode rule, Object value) {
        if (rule.has("is")) return equalsText(value, rule.get("is").asText());
        if (rule.has("in")) {
            for (JsonNode v : rule.get("in")) if (equalsText(value, v.asText())) return true;
            return false;
        }
        if (rule.has("notIn")) {
            for (JsonNode v : rule.get("notIn")) if (equalsText(value, v.asText())) return false;
            return true;
        }
        if (rule.has("has")) {
            String want = rule.get("has").asText();
            if (value instanceof Collection<?> c) return c.stream().anyMatch(x -> equalsText(x, want));
            return equalsText(value, want);
        }
        throw new IllegalArgumentException("Rule needs is, in, notIn or has: " + rule);
    }

    private static boolean equalsText(Object value, String want) {
        if (value == null) return false;
        if (value instanceof Boolean b) return Objects.equals(b ? "yes" : "no", want) || Objects.equals(b.toString(), want);
        return Objects.equals(value.toString(), want);
    }

    @Override
    public void validate(JsonNode rule) {
        if (rule == null || rule.isNull()) return;
        if (!rule.isObject()) throw new IllegalArgumentException("A rule must be a JSON object");
        if (rule.has("all") || rule.has("any")) {
            JsonNode list = rule.has("all") ? rule.get("all") : rule.get("any");
            if (!list.isArray() || list.isEmpty()) throw new IllegalArgumentException("all and any need a non-empty list");
            list.forEach(this::validate);
            return;
        }
        if (rule.has("not")) { validate(rule.get("not")); return; }
        if (!rule.has("attr")) throw new IllegalArgumentException("A condition needs attr: " + rule);
        if (!(rule.has("is") || rule.has("in") || rule.has("notIn") || rule.has("has")))
            throw new IllegalArgumentException("A condition needs is, in, notIn or has: " + rule);
        if ((rule.has("in") && !rule.get("in").isArray()) || (rule.has("notIn") && !rule.get("notIn").isArray()))
            throw new IllegalArgumentException("in and notIn need a list: " + rule);
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(60)
    public static final class Description extends PartDescription {
        public Description() {
            super("json-rule-engine", "Who a document or duty covers",
                    "Every reader page that says whether something applies to you, the register, downloads and the weekly email.",
                    List.of(
                            "A rule is a small JSON tree: \"all\" (every part matches), \"any\" (at least one matches) and \"not\".",
                            "A condition names a profile answer (\"attr\") and asks \"is\", \"in\", \"notIn\", or \"has\" for answers that hold a list, such as activities.",
                            "A document, chapter or duty with no rule covers everyone.",
                            "Yes and no answers match \"yes\" and \"no\" as well as true and false.",
                            "An editor's rule is checked before it is saved: every part must be one of these shapes."),
                    List.of(
                            "Answers are compared as exact text. There are no ranges, numbers or dates, so a size threshold has to be an answer option.",
                            "A reader who hasn't answered a question doesn't match a condition on it, except \"notIn\", which they pass.",
                            "The check before saving doesn't know which questions exist, so a misspelt answer name saves and then matches nobody."));
        }
    }
}
