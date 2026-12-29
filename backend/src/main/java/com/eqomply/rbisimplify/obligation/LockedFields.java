package com.eqomply.rbisimplify.obligation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * The names of the fields an editor can change on a duty. A changed field is locked on the obligation
 * ({@link Obligation#lockedFields}) and a later AI reading of its document never overwrites it. Pure.
 */
public final class LockedFields {
    private LockedFields() {}

    public static final String TITLE = "title";
    public static final String PLAIN = "plain";
    public static final String DUE = "due";
    public static final String PARA = "para";
    public static final String ADDRESS = "address";
    public static final String DUTY_TYPE = "dutyType";
    public static final String FUNCTIONS = "functions";
    public static final String BEARER = "bearer";

    /** Every lockable field, in the order they are listed. */
    public static final List<String> ALL = List.of(TITLE, PLAIN, DUE, PARA, ADDRESS, DUTY_TYPE, FUNCTIONS, BEARER);

    public static boolean known(String field) { return ALL.contains(field); }

    /** {@code current} with {@code added} put in, each once, in {@link #ALL}'s order. */
    public static List<String> with(Collection<String> current, Collection<String> added) {
        Set<String> all = new java.util.HashSet<>(current == null ? List.of() : current);
        all.addAll(added);
        List<String> out = new ArrayList<>();
        for (String f : ALL) if (all.contains(f)) out.add(f);
        return out;
    }
}
