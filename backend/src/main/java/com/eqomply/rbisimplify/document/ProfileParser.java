package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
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

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(70)
    public static final class Description extends PartDescription {
        public Description() {
            super("profile-parser", "A reader's profile",
                    "Every reader page and download that takes a profile.",
                    List.of(
                            "A reader has no account. Their profile (entity type and answers) travels as JSON in the page address, and the server keeps none of it."),
                    List.of(
                            "Anything that isn't a JSON object is refused.",
                            "Answers aren't checked against the entity type's questions. An unknown answer matches nothing."));
        }
    }
}
