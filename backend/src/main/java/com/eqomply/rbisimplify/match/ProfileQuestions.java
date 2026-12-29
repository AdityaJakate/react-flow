package com.eqomply.rbisimplify.match;

import com.eqomply.rbisimplify.applicability.Condition;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Words for rule conditions, taken from one entity type's setup questions: the question's label, the option labels
 * of an answer and of what a rule needs. Values without a label are shown as they are.
 */
public final class ProfileQuestions {
    public static final String ENTITY_TYPE = "entityType";
    static final String ENTITY_TYPE_QUESTION = "Entity type";
    static final String NO_TYPE_LISTED = "No entity type is listed for this document yet";
    static final String NOT_ANSWERED_NEEDS = "Nothing listed";

    private record Question(String label, String type, Map<String, String> optionLabels) {}

    private final Map<String, String> typeNames;
    private final Map<String, Question> questions;
    private final com.eqomply.rbisimplify.entitytype.EntityClassAliases aliases;

    private ProfileQuestions(Map<String, String> typeNames, Map<String, Question> questions,
                             com.eqomply.rbisimplify.entitytype.EntityClassAliases aliases) {
        this.typeNames = typeNames; this.questions = questions; this.aliases = aliases;
    }

    /** @param typeNames entity type code to name; @param schema the chosen type's attribute schema (may be null) */
    public static ProfileQuestions of(Map<String, String> typeNames, JsonNode schema) {
        return of(typeNames, schema, com.eqomply.rbisimplify.entitytype.EntityClassAliases.NONE);
    }

    /** {@link #of(Map, JsonNode)}, naming an older class value (NBFC-D) with what it is now. */
    public static ProfileQuestions of(Map<String, String> typeNames, JsonNode schema, com.eqomply.rbisimplify.entitytype.EntityClassAliases aliases) {
        Map<String, Question> qs = new HashMap<>();
        if (schema != null) for (JsonNode f : schema.path("fields")) {
            Map<String, String> labels = new HashMap<>();
            for (JsonNode o : f.path("options")) {
                if (o.isObject()) labels.put(o.path("value").asText(), o.path("label").asText(o.path("value").asText()));
                else labels.put(o.asText(), o.asText());
            }
            qs.put(f.path("key").asText(), new Question(f.path("label").asText(f.path("key").asText()), f.path("type").asText(), labels));
        }
        return new ProfileQuestions(Map.copyOf(typeNames), qs,
                aliases == null ? com.eqomply.rbisimplify.entitytype.EntityClassAliases.NONE : aliases);
    }

    public String question(String attr) {
        if (ENTITY_TYPE.equals(attr)) return ENTITY_TYPE_QUESTION;
        Question q = questions.get(attr);
        return q == null ? attr : q.label();
    }

    /** The reader's answer in words; null when not answered (or an empty list). */
    public String answer(String attr, Object value) {
        if (value == null) return null;
        if (value instanceof Collection<?> c) {
            if (c.isEmpty()) return null;
            return c.stream().map(v -> label(attr, String.valueOf(v))).collect(Collectors.joining(", "));
        }
        if (value instanceof Boolean b) return b ? "Yes" : "No";
        return label(attr, value.toString());
    }

    /** What the condition needs, such as "One of: Middle Layer, Upper Layer" or "Includes: Gold loans". */
    public String ruleNeeds(Condition c) {
        List<String> labels = c.values().stream().map(v -> label(c.attr(), v)).toList();
        if (labels.isEmpty()) return ENTITY_TYPE.equals(c.attr()) && !excludes(c) ? NO_TYPE_LISTED : NOT_ANSWERED_NEEDS;
        String list = String.join(", ", labels);
        boolean many = labels.size() > 1;
        return switch (c.op()) {
            case HAS -> (c.negated() ? "Does not include: " : "Includes: ") + list;
            case IS, IN -> c.negated() ? (many ? "Not one of: " : "Not: ") + list : (many ? "One of: " : "") + list;
            case NOT_IN -> c.negated() ? (many ? "One of: " : "") + list : (many ? "Not one of: " : "Not: ") + list;
        };
    }

    private static boolean excludes(Condition c) {
        return (c.op() == Condition.Op.NOT_IN) != c.negated();
    }

    private String label(String attr, String value) {
        var old = aliases.byName(value);
        if (old.isPresent() && !typeNames.containsKey(value)) {
            var a = old.get();
            String now = typeNames.getOrDefault(a.entityType(), a.entityType())
                    + (a.layerKnown() ? ", " + String.join(" or ", a.layers()) : "");
            return value + " (an older class, now " + now + ")";
        }
        if (ENTITY_TYPE.equals(attr)) return typeNames.getOrDefault(value, value);
        Question q = questions.get(attr);
        if (q != null && "yesno".equals(q.type())) return yesNo(value);
        if (q == null) return value;
        return q.optionLabels().getOrDefault(value, value);
    }

    private static String yesNo(String value) {
        return switch (value.toLowerCase()) {
            case "yes", "true" -> "Yes";
            case "no", "false" -> "No";
            default -> value;
        };
    }
}
