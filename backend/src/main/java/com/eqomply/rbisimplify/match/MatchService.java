package com.eqomply.rbisimplify.match;

import com.eqomply.rbisimplify.applicability.ApplicabilityEngine;
import com.eqomply.rbisimplify.entitytype.EntityClassAliasRepository;
import com.eqomply.rbisimplify.entitytype.EntityClassAliases;
import com.eqomply.rbisimplify.entitytype.EntityType;
import com.eqomply.rbisimplify.entitytype.EntityTypeRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Builds a {@link ProfileMatch} for a reader's answers: the chosen type's questions, every chapter rule and the older
 * class names ({@link EntityClassAliases}), read once.
 */
@Service
public class MatchService {
    private final ApplicabilityEngine engine;
    private final EntityTypeRepository entityTypes;
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final EntityClassAliasRepository aliases;

    public MatchService(ApplicabilityEngine engine, EntityTypeRepository entityTypes, JdbcTemplate jdbc, ObjectMapper mapper,
                        EntityClassAliasRepository aliases) {
        this.engine = engine; this.entityTypes = entityTypes; this.jdbc = jdbc; this.mapper = mapper; this.aliases = aliases;
    }

    /** Empty when the reader has not chosen an entity type. */
    public Optional<ProfileMatch> forProfile(Map<String, Object> profile) {
        Object typeCode = profile.get(ProfileQuestions.ENTITY_TYPE);
        if (typeCode == null) return Optional.empty();
        List<EntityType> types = entityTypes.findAll();
        Map<String, String> names = types.stream().collect(Collectors.toMap(t -> t.code, t -> t.name));
        JsonNode schema = types.stream().filter(t -> t.code.equals(typeCode.toString())).findFirst()
                .map(t -> t.attributeSchema).orElse(null);
        EntityClassAliases old = aliases.load();
        return Optional.of(new ProfileMatch(engine, profile, ProfileQuestions.of(names, schema, old), chapterRules(), old));
    }

    private Map<Long, List<JsonNode>> chapterRules() {
        Map<Long, List<JsonNode>> out = new HashMap<>();
        jdbc.query("select document_id, applicability::text from chapter where applicability is not null and jsonb_typeof(applicability) = 'object'",
                rs -> { out.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>()).add(read(rs.getString(2))); });
        return out;
    }

    private JsonNode read(String json) {
        try {
            return mapper.readTree(json);
        } catch (Exception e) {
            throw new IllegalStateException("Chapter rule is not JSON: " + json, e);
        }
    }
}
