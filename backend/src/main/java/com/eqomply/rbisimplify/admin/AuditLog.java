package com.eqomply.rbisimplify.admin;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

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
}
