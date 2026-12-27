package com.eqomply.rbisimplify.applicability;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Property: for any rule and profile, {@code explain} gives the same verdict as {@code matches}, and every condition it
 * lists agrees with that verdict (held when it matched, failed when it did not).
 */
class ExplainAgreesWithMatchesTest {
    private static final String[] ATTRS = {"entityType", "layer", "activities", "takesDeposits"};
    private static final String[] VALUES = {"NBFC", "SCB", "Middle Layer", "Base Layer", "goldLoan", "msme", "yes", "no"};

    private final JsonRuleEngine engine = new JsonRuleEngine();
    private final ObjectMapper om = new ObjectMapper();
    private final Random random = new Random(20261226);

    @Test
    void explainSaysAppliesExactlyWhenMatches() {
        for (int i = 0; i < 5_000; i++) {
            JsonNode rule = rule(3);
            Map<String, Object> profile = profile();
            Explanation e = engine.explain(rule, profile);
            assertThat(e.matches()).as("%s against %s", rule, profile).isEqualTo(engine.matches(rule, profile));
            assertThat(e.conditions()).as("%s against %s", rule, profile).allMatch(c -> c.met() == e.matches());
        }
    }

    private JsonNode rule(int depth) {
        int kind = depth == 0 ? 3 : random.nextInt(4);
        if (kind == 3) return leaf();
        if (kind == 2) return om.createObjectNode().set("not", rule(depth - 1));
        ArrayNode parts = om.createArrayNode();
        for (int n = 1 + random.nextInt(3); n > 0; n--) parts.add(rule(depth - 1));
        return om.createObjectNode().set(kind == 0 ? "all" : "any", parts);
    }

    private JsonNode leaf() {
        ObjectNode leaf = om.createObjectNode().put("attr", pick(ATTRS));
        switch (random.nextInt(4)) {
            case 0 -> leaf.put("is", pick(VALUES));
            case 1 -> leaf.set("in", values());
            case 2 -> leaf.set("notIn", values());
            default -> leaf.put("has", pick(VALUES));
        }
        return leaf;
    }

    private ArrayNode values() {
        ArrayNode list = om.createArrayNode();
        for (int n = 1 + random.nextInt(3); n > 0; n--) list.add(pick(VALUES));
        return list;
    }

    private Map<String, Object> profile() {
        Map<String, Object> p = new HashMap<>();
        for (String a : ATTRS) {
            int r = random.nextInt(4);
            if (r == 0) continue; // not answered
            if (a.equals("activities")) p.put(a, r == 1 ? List.of() : List.of(pick(VALUES), pick(VALUES)));
            else if (a.equals("takesDeposits") && r == 1) p.put(a, random.nextBoolean());
            else p.put(a, pick(VALUES));
        }
        return p;
    }

    private String pick(String[] from) {
        return from[random.nextInt(from.length)];
    }
}
