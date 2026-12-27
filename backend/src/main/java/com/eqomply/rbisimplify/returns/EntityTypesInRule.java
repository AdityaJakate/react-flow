package com.eqomply.rbisimplify.returns;

import com.eqomply.rbisimplify.match.ProfileQuestions;
import com.eqomply.rbisimplify.returns.ReturnFilers.Type;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.EnumSet;
import java.util.Set;

/**
 * The entity types a document's applicability rule names in its {"attr": "entityType", "is": …} or {…, "in": […]}
 * conditions, inside "all" and "any" at any depth; a condition under "not" names types the document does not cover,
 * so it is skipped. Pure.
 */
public final class EntityTypesInRule {
    private EntityTypesInRule() {}

    /** Empty when the rule names no entity type this app knows. */
    public static Set<Type> of(JsonNode rule) {
        Set<Type> out = EnumSet.noneOf(Type.class);
        collect(rule, out);
        return out;
    }

    private static void collect(JsonNode node, Set<Type> out) {
        if (node == null) return;
        if (node.isObject() && ProfileQuestions.ENTITY_TYPE.equals(node.path("attr").asText())) {
            if (node.path("in").isArray()) for (JsonNode v : node.get("in")) typeOf(v.asText(), out);
            if (node.path("is").isTextual()) typeOf(node.get("is").asText(), out);
        }
        if (node.isArray()) for (JsonNode child : node) collect(child, out);
        else if (node.isObject()) {
            collect(node.get("all"), out);
            collect(node.get("any"), out);
        }
    }

    private static void typeOf(String code, Set<Type> out) {
        for (Type t : Type.values()) if (t.name().equals(code)) out.add(t);
    }
}
