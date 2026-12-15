package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.document.Document;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Something a regulated entity has to do because of a document. In RBI Simplify it is read-only guidance;
 * a compliance module can attach owners, status and evidence to it without changing this table.
 */
@Entity
@Table(name = "obligation")
public class Obligation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String code;
    @ManyToOne(optional = false) @JoinColumn(name = "document_id") public Document document;
    public String para;
    public String title;
    public String plain;
    public String quote;
    @JdbcTypeCode(SqlTypes.JSON) public List<String> steps = new ArrayList<>();
    public String priority;
    @Column(name = "due_on") public LocalDate dueOn;
    @JdbcTypeCode(SqlTypes.JSON) public JsonNode applicability;
    @Column(name = "sort_order") public int sortOrder;
    /** "editor" when a person wrote it, "ai" when the AI read it from the document's text. */
    public String source = "editor";
}
