package com.eqomply.rbisimplify.review;

import jakarta.persistence.*;

import java.time.Instant;

/** A reader's "Report an error" on a duty: their message and, if they gave one, how to reach them. Nothing else. */
@Entity
@Table(name = "error_report")
public class ErrorReport {
    public static final String NEW = "new";
    public static final String DONE = "done";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(name = "obligation_code") public String obligationCode;
    public String message;
    public String contact;
    @Column(name = "created_at") public Instant createdAt;
    public String status = NEW;
}
