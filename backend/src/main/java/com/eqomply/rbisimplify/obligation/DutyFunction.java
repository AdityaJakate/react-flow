package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.common.DbValued;

/**
 * A function in a regulated entity that carries a duty out. Stored as a JSON array of the database spellings, in
 * the order of this enum.
 */
public enum DutyFunction implements DbValued {
    BOARD("board"), ACB("acb"), RMC("rmc"), ALCO("alco"), ITSC_CISO("itsc_ciso"), CCO("cco"),
    PRINCIPAL_OFFICER("principal_officer"), NODAL_OFFICER("nodal_officer"), INTERNAL_AUDIT("internal_audit"),
    CREDIT("credit"), OPS("ops");

    private final String dbValue;

    DutyFunction(String dbValue) { this.dbValue = dbValue; }

    @Override public String dbValue() { return dbValue; }
}
