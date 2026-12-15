package com.eqomply.rbisimplify.document;

import jakarta.persistence.*;

@Entity
@Table(name = "document_version")
public class DocumentVersion {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "document_id") public Document document;
    public String label;
    public String dated;
    public String note;
    @Column(name = "is_current") public boolean current;
    @Column(name = "sort_order") public int sortOrder;
}
