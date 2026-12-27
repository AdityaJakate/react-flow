package com.eqomply.rbisimplify.common;

/** An enum stored in the database under its own spelling, such as 'half_yearly' or 'Withdrawn'. */
public interface DbValued {
    String dbValue();

    static <E extends Enum<E> & DbValued> E fromDb(Class<E> type, String value) {
        if (value == null) return null;
        for (E e : type.getEnumConstants()) if (e.dbValue().equals(value)) return e;
        throw new IllegalArgumentException("Unknown " + type.getSimpleName() + ": " + value);
    }
}
