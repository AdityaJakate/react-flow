package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.common.DbValueConverter;
import com.eqomply.rbisimplify.common.DbValued;
import jakarta.persistence.Converter;

/**
 * Whose rule says who a duty covers: INHERITED while it is the document's own (as the AI and the seed set it),
 * EDITOR once an editor has set it. An AI re-run keeps an editor's rule.
 */
public enum ApplicabilityFrom implements DbValued {
    INHERITED("inherited"), EDITOR("editor");

    private final String dbValue;

    ApplicabilityFrom(String dbValue) { this.dbValue = dbValue; }

    @Override public String dbValue() { return dbValue; }

    @Converter(autoApply = true)
    public static class JpaConverter extends DbValueConverter<ApplicabilityFrom> {
        public JpaConverter() { super(ApplicabilityFrom.class); }
    }
}
