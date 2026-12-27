package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.common.DbValueConverter;
import com.eqomply.rbisimplify.common.DbValued;
import jakarta.persistence.Converter;

/** How an obligation's due date is set. */
public enum DueKind implements DbValued {
    FIXED("fixed"), RECURRING("recurring"), EVENT("event"), ONGOING("ongoing"), UNDATED("undated"), TAKES_EFFECT("takes_effect");

    private final String dbValue;

    DueKind(String dbValue) { this.dbValue = dbValue; }

    @Override public String dbValue() { return dbValue; }

    @Converter(autoApply = true)
    public static class JpaConverter extends DbValueConverter<DueKind> {
        public JpaConverter() { super(DueKind.class); }
    }
}
