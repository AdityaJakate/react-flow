package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.common.DbValueConverter;
import com.eqomply.rbisimplify.common.DbValued;
import com.eqomply.rbisimplify.document.Document;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;

/** One change to the register, and the document whose arrival caused it. Written only by {@link ObligationChangeLog}. */
@Entity
@Table(name = "obligation_change")
public class ObligationChange {
    public enum Kind implements DbValued {
        ADDED("added"), CHANGED("changed"), RETIRED("retired"), REVIEWED("reviewed");

        private final String dbValue;
        Kind(String dbValue) { this.dbValue = dbValue; }
        @Override public String dbValue() { return dbValue; }

        @Converter(autoApply = true)
        public static class JpaConverter extends DbValueConverter<Kind> {
            public JpaConverter() { super(Kind.class); }
        }
    }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "obligation_id") public Obligation obligation;
    @ManyToOne(optional = false) @JoinColumn(name = "document_id") public Document document;
    public Kind kind;
    @Column(name = "effective_from") public LocalDate effectiveFrom;
    @Column(name = "changed_at") public Instant changedAt;
    public String actor;
    @JdbcTypeCode(SqlTypes.JSON) public JsonNode detail;
}
