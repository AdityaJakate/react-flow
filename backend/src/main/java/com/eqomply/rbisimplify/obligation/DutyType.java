package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.common.DbValueConverter;
import com.eqomply.rbisimplify.common.DbValued;
import jakarta.persistence.Converter;

/** What kind of duty an obligation is. PROCESS is also what a duty is when nothing more specific fits. */
public enum DutyType implements DbValued {
    POLICY("policy"), RETURN("return"), DISCLOSURE("disclosure"), BOARD_APPROVAL("board_approval"), PROCESS("process"),
    PROHIBITION("prohibition"), RECORDS("records");

    private final String dbValue;

    DutyType(String dbValue) { this.dbValue = dbValue; }

    @Override public String dbValue() { return dbValue; }

    @Converter(autoApply = true)
    public static class JpaConverter extends DbValueConverter<DutyType> {
        public JpaConverter() { super(DutyType.class); }
    }
}
