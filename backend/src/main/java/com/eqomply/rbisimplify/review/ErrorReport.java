package com.eqomply.rbisimplify.review;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * A reader's "Looks wrong" report on a duty: its type, their message, where it stands and a private tracking token.
 * Their contact, if they gave one, is kept apart ({@link ReportContact}).
 */
@Entity
@Table(name = "error_report")
public class ErrorReport {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(name = "obligation_code") public String obligationCode;
    public String message;
    @Column(name = "created_at") public Instant createdAt;
    /** {@link ReportKinds} statuses: received, being_checked, fixed, no_change. */
    public String status = ReportKinds.RECEIVED;
    /** {@link ReportKinds} types. */
    public String type = ReportKinds.OTHER;
    /** What the editor tells the reader on the tracking page. */
    @Column(name = "status_note") public String statusNote;
    @Column(name = "status_changed_at") public Instant statusChangedAt;
    @Column(name = "closed_at") public Instant closedAt;
    /** The reader's tracking link; null for reports sent before tracking existed. */
    public String token;
}
