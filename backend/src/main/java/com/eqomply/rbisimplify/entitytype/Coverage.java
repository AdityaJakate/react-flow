package com.eqomply.rbisimplify.entitytype;

import com.eqomply.rbisimplify.common.DbValueConverter;
import com.eqomply.rbisimplify.common.DbValued;
import jakarta.persistence.Converter;

/** How well an entity type is covered: an editor's data pack, AI write-ups only, or nothing loaded yet. */
public enum Coverage implements DbValued {
    EDITED("edited"), AI_ONLY("ai_only"), NONE("none");

    private final String dbValue;
    Coverage(String dbValue) { this.dbValue = dbValue; }
    @Override public String dbValue() { return dbValue; }

    @Converter(autoApply = true)
    public static class JpaConverter extends DbValueConverter<Coverage> {
        public JpaConverter() { super(Coverage.class); }
    }
}
