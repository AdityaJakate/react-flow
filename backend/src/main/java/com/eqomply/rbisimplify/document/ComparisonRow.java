package com.eqomply.rbisimplify.document;

import jakarta.persistence.*;

@Entity
@Table(name = "comparison_row")
public class ComparisonRow {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "comparison_id") public Comparison comparison;
    public String para;
    public String kind;
    @Column(name = "old_text") public String oldText;
    @Column(name = "new_text") public String newText;
    public String note;
    @Column(name = "sort_order") public int sortOrder;
}
