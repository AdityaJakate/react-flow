package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.common.DbValueConverter;
import com.eqomply.rbisimplify.common.DbValued;
import jakarta.persistence.Converter;

/** Whether a person has checked an obligation against RBI's text. */
public enum ReviewState implements DbValued {
    UNCHECKED("unchecked"), REVIEWED("reviewed");

    private final String dbValue;

    ReviewState(String dbValue) { this.dbValue = dbValue; }

    @Override public String dbValue() { return dbValue; }

    @Converter(autoApply = true)
    public static class JpaConverter extends DbValueConverter<ReviewState> {
        public JpaConverter() { super(ReviewState.class); }
    }
}
