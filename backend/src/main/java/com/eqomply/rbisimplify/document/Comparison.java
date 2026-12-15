package com.eqomply.rbisimplify.document;

import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "comparison")
public class Comparison {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @OneToOne(optional = false) @JoinColumn(name = "document_id") public Document document;
    @Column(name = "old_label") public String oldLabel;
    @Column(name = "new_label") public String newLabel;
    public String line;
    @OneToMany(mappedBy = "comparison", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder") public List<ComparisonRow> rows = new ArrayList<>();
}
