package com.eqomply.rbisimplify.review;

/**
 * When a document counts for an entity type: its rule names the type under entityType ({"attr": "entityType",
 * "is": "NBFC"} or "in": [...], anywhere in the rule). The same test as entity_type coverage (V39), as SQL to reuse.
 */
final class DocumentEntityTypes {
    private DocumentEntityTypes() {}

    /** A boolean SQL test on document alias {@code d}: does its rule name the type that {@code typeCode} (SQL) holds. */
    static String namesType(String typeCode) {
        return "jsonb_path_exists(d.applicability, '$.** ? (@.attr == \"entityType\" && (@.is == $c || @.in[*] == $c))', "
                + "jsonb_build_object('c', " + typeCode + "))";
    }

    /** {@link #namesType} with one JDBC parameter: the type code. */
    static final String NAMES_TYPE = namesType("?::text");

    /** The obligations that count in the register: not retired and not a bare "rules take effect" line. */
    static final String IN_REGISTER = "o.retired_at is null and o.due_kind is distinct from 'takes_effect'";

    /**
     * {@link #IN_REGISTER}, and the regulated entity's own duty (another bearer's duty is kept but out of the register),
     * or one waiting for a second check ({@link com.eqomply.rbisimplify.obligation.Obligation#inEntityRegister}).
     */
    static final String IN_ENTITY_REGISTER = IN_REGISTER + " and (o.bearer = 'entity' or o.second_check is not null)";
}
