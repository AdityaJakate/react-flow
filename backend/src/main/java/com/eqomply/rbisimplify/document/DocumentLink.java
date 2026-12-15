package com.eqomply.rbisimplify.document;

import jakarta.persistence.*;

/** A typed link between two documents, such as "Changed by", "Replaced" or "Started as". */
@Entity
@Table(name = "document_link")
public class DocumentLink {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "from_doc_id") public Document from;
    @ManyToOne(optional = false) @JoinColumn(name = "to_doc_id") public Document to;
    public String relation;
    @Column(name = "sort_order") public int sortOrder;
}
