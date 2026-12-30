package com.eqomply.rbisimplify.review;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * A checked line sampled for the blind audit. {@code acceptedBy} keeps the auditor apart from the editor who checked
 * it, and is never shown in the audit queue.
 */
@Entity
@Table(name = "obligation_audit")
public class ObligationAudit {
    public static final String OPEN = "open", PASSED = "passed", FAILED = "failed", CANCELLED = "cancelled";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(name = "obligation_code") public String obligationCode;
    @Column(name = "review_id") public Long reviewId;
    @Column(name = "sample_kind") public String sampleKind;
    @Column(name = "duty_type") public String dutyType;
    @Column(name = "batch_id") public String batchId;
    @Column(name = "accepted_by") public String acceptedBy;
    @Column(name = "sampled_at") public Instant sampledAt;
    public String status = OPEN;
    @Column(name = "reason_code") public String reasonCode;
    public String note;
    @Column(name = "audited_by") public String auditedBy;
    @Column(name = "audited_at") public Instant auditedAt;
}
