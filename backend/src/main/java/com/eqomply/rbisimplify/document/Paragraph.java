package com.eqomply.rbisimplify.document;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "paragraph")
public class Paragraph {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "chapter_id") public Chapter chapter;
    @ManyToOne(optional = false) @JoinColumn(name = "document_id") public Document document;
    public String no;
    public String heading;
    public String body;
    public String plain;
    public String note;
    @JdbcTypeCode(SqlTypes.JSON) public JsonNode history;
    @JdbcTypeCode(SqlTypes.JSON) public List<String> refs = new ArrayList<>();
    @Column(name = "change_label") public String changeLabel;
    @Column(name = "sort_order") public int sortOrder;
    /** When this paragraph comes into force, if later than its document. */
    @Column(name = "effective_from") public java.time.LocalDate effectiveFrom;
}
