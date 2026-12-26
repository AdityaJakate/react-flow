package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.common.DbValueConverter;
import com.eqomply.rbisimplify.common.DbValued;
import jakarta.persistence.Converter;

/** Who set an obligation's duty type and functions: our keyword rules, the AI, or an editor. */
public enum ClassifiedBy implements DbValued {
    RULES("rules"), AI("ai"), EDITOR("editor");

    private final String dbValue;

    ClassifiedBy(String dbValue) { this.dbValue = dbValue; }

    @Override public String dbValue() { return dbValue; }

    @Converter(autoApply = true)
    public static class JpaConverter extends DbValueConverter<ClassifiedBy> {
        public JpaConverter() { super(ClassifiedBy.class); }
    }
}
