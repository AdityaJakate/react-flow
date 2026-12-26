package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.common.DbValueConverter;
import com.eqomply.rbisimplify.common.DbValued;
import jakarta.persistence.Converter;

/** How often a recurring obligation falls due. */
public enum DueFrequency implements DbValued {
    DAILY("daily"), WEEKLY("weekly"), FORTNIGHTLY("fortnightly"), MONTHLY("monthly"), QUARTERLY("quarterly"), HALF_YEARLY("half_yearly"), ANNUAL("annual");

    private final String dbValue;

    DueFrequency(String dbValue) { this.dbValue = dbValue; }

    @Override public String dbValue() { return dbValue; }

    @Converter(autoApply = true)
    public static class JpaConverter extends DbValueConverter<DueFrequency> {
        public JpaConverter() { super(DueFrequency.class); }
    }
}
