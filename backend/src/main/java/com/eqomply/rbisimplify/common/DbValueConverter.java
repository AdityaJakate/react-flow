package com.eqomply.rbisimplify.common;

import jakarta.persistence.AttributeConverter;

/** Base for JPA converters of {@link DbValued} enums. Subclasses only name the enum. */
public abstract class DbValueConverter<E extends Enum<E> & DbValued> implements AttributeConverter<E, String> {
    private final Class<E> type;

    protected DbValueConverter(Class<E> type) { this.type = type; }

    @Override
    public String convertToDatabaseColumn(E value) { return value == null ? null : value.dbValue(); }

    @Override
    public E convertToEntityAttribute(String value) { return DbValued.fromDb(type, value); }
}
