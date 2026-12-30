package com.eqomply.rbisimplify.entitytype;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/** Reads the older class names (table entity_class_alias) into {@link EntityClassAliases}. */
@Component
public class EntityClassAliasRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json = new ObjectMapper();

    public EntityClassAliasRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** Every alias, read now (the table is small and editors may change it in the database). */
    public EntityClassAliases load() {
        List<EntityClassAliases.Alias> rows = jdbc.query("""
                select old_name, new_entity_type_code, layers::text, nbfc_type, also_written, note from entity_class_alias order by old_name""",
                (rs, n) -> new EntityClassAliases.Alias(rs.getString(1), rs.getString(2), layers(rs.getString(3)), rs.getString(4),
                        rs.getString(5) == null ? List.of() : Arrays.stream(rs.getString(5).split("\\|")).map(String::strip)
                                .filter(s -> !s.isEmpty()).toList(), rs.getString(6)));
        return new EntityClassAliases(rows);
    }

    private List<String> layers(String text) {
        if (text == null || text.isBlank()) return List.of();
        try {
            return json.readValue(text, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }
}
