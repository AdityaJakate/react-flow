package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.regulator.Regulator;
import jakarta.persistence.*;

/** A list page on the regulator's own site that documents are catalogued from, such as RBI's Master Directions for NBFCs. */
@Entity
@Table(name = "source_listing")
public class SourceListing {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "regulator_id") public Regulator regulator;
    @Column(name = "external_id") public String externalId;
    public String category;
    public String name;
    public String url;
    @Column(name = "sort_order") public int sortOrder;

    public String label() {
        return category + " · " + name;
    }
}
