package com.eqomply.rbisimplify.applicability;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;

/**
 * Decides whether a rule matches an entity profile. The default implementation reads JSON condition rules;
 * another implementation (for example one backed by a compliance tool's own rule engine) can replace it as a bean.
 */
public interface ApplicabilityEngine {
    boolean matches(JsonNode rule, Map<String, Object> profile);

    /** Throws IllegalArgumentException when the rule is not well formed. */
    void validate(JsonNode rule);
}
