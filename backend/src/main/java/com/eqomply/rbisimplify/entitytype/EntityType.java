package com.eqomply.rbisimplify.entitytype;

import com.eqomply.rbisimplify.regulator.Regulator;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A kind of regulated entity (NBFC, bank...). Its attribute schema drives the setup form and the applicability rules. */
@Entity
@Table(name = "entity_type")
public class EntityType {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "regulator_id") public Regulator regulator;
    public String code;
    public String name;
    public String description;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "attribute_schema") public JsonNode attributeSchema;
    public boolean loaded;
    @Column(name = "sort_order") public int sortOrder;
    /** Computed from the documents that apply to the type by {@link CoverageService}; never set by hand. */
    public Coverage coverage = Coverage.NONE;
}
