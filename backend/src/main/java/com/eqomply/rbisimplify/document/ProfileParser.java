package com.eqomply.rbisimplify.document;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/** Visitors have no account; their profile travels as JSON in the query string. */
@Component
public class ProfileParser {
    private final ObjectMapper mapper;

    public ProfileParser(ObjectMapper mapper) { this.mapper = mapper; }

    public Map<String, Object> parse(String json) {
        if (json == null || json.isBlank()) return new HashMap<>();
        try {
            return mapper.readValue(json, new TypeReference<HashMap<String, Object>>() {});
        } catch (Exception e) {
            throw new IllegalArgumentException("profile must be a JSON object");
        }
    }
}
