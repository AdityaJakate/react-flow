package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.common.DbValueConverter;
import com.eqomply.rbisimplify.common.DbValued;
import jakarta.persistence.Converter;

/** How a document stopped applying. */
public enum EndKind implements DbValued {
    WITHDRAWN("Withdrawn"), SUPERSEDED("Superseded"), REPEALED("Repealed");

    private final String dbValue;

    EndKind(String dbValue) { this.dbValue = dbValue; }

    @Override public String dbValue() { return dbValue; }

    public static EndKind fromDb(String value) { return DbValued.fromDb(EndKind.class, value); }

    @Converter(autoApply = true)
    public static class JpaConverter extends DbValueConverter<EndKind> {
        public JpaConverter() { super(EndKind.class); }
    }
}
