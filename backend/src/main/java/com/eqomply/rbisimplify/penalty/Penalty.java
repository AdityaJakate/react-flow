package com.eqomply.rbisimplify.penalty;

import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.regulator.Regulator;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** A published enforcement action, linked to the document and paragraph it was imposed under when known. */
@Entity
@Table(name = "penalty")
public class Penalty {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String code;
    @ManyToOne(optional = false) @JoinColumn(name = "regulator_id") public Regulator regulator;
    @Column(name = "order_date") public LocalDate orderDate;
    @Column(name = "press_date") public LocalDate pressDate;
    @Column(name = "press_url") public String pressUrl;
    @Column(name = "entity_name") public String entityName;
    @Column(name = "amount_lakh") public BigDecimal amountLakh;
    public String finding;
    @ManyToOne @JoinColumn(name = "document_id") public Document document;
    public String para;
    @Column(name = "rule_note") public String ruleNote;
    @JdbcTypeCode(SqlTypes.JSON) public List<String> steps = new ArrayList<>();
}
