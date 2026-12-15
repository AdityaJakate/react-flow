package com.eqomply.rbisimplify.document;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "chapter")
public class Chapter {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "document_id") public Document document;
    public String code;
    public String name;
    @Column(name = "rule_label") public String ruleLabel;
    @JdbcTypeCode(SqlTypes.JSON) public JsonNode applicability;
    @Column(name = "sort_order") public int sortOrder;
    @OneToMany(mappedBy = "chapter", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder") public List<Paragraph> paragraphs = new ArrayList<>();
}
