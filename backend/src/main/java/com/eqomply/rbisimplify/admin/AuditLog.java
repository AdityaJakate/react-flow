package com.eqomply.rbisimplify.admin;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

/** Who did what to which record, for editors' actions. */
@Entity
@Table(name = "audit_log")
public class AuditLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String actor;
    public String action;
    public String entity;
    @Column(name = "entity_id") public String entityId;
    @JdbcTypeCode(SqlTypes.JSON) public JsonNode detail;
    public Instant at = Instant.now();

    /** One editor action on one record. {@code detail} may be null. */
    public static AuditLog of(String actor, String action, String entity, String entityId, JsonNode detail) {
        AuditLog a = new AuditLog();
        a.actor = actor; a.action = action; a.entity = entity; a.entityId = entityId; a.detail = detail;
        return a;
    }
}
