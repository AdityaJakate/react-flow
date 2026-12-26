package com.eqomply.rbisimplify.digest;

import com.eqomply.rbisimplify.common.DbValueConverter;
import com.eqomply.rbisimplify.common.DbValued;
import jakarta.persistence.Converter;

/** A subscription waits for its confirm link, then gets the weekly email until the reader stops it. */
public enum DigestStatus implements DbValued {
    PENDING("pending"), ACTIVE("active"), UNSUBSCRIBED("unsubscribed");

    private final String dbValue;

    DigestStatus(String dbValue) { this.dbValue = dbValue; }

    @Override public String dbValue() { return dbValue; }

    @Converter(autoApply = true)
    public static class JpaConverter extends DbValueConverter<DigestStatus> {
        public JpaConverter() { super(DigestStatus.class); }
    }
}
