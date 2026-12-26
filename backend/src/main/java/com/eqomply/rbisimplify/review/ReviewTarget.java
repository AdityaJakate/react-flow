package com.eqomply.rbisimplify.review;

import jakarta.persistence.*;

import java.time.LocalDate;

/** An editor's target for how much of one entity type's register is checked by a person, and by when. */
@Entity
@Table(name = "review_target")
public class ReviewTarget {
    @Id @Column(name = "entity_type_code") public String entityTypeCode;
    @Column(name = "target_percent") public int targetPercent;
    @Column(name = "target_by") public LocalDate targetBy;
    public String note;
}
