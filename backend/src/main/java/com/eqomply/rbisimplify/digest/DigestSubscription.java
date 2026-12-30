package com.eqomply.rbisimplify.digest;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/** One reader's weekly email: their address, setup answers and the terms version they saw, and nothing else about them. */
@Entity
@Table(name = "digest_subscription")
public class DigestSubscription {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String email;
    @JdbcTypeCode(SqlTypes.JSON) public JsonNode profile;
    @Column(name = "confirm_token") public String confirmToken;
    @Column(name = "unsubscribe_token") public String unsubscribeToken;
    public DigestStatus status = DigestStatus.PENDING;
    @Column(name = "created_at") public Instant createdAt;
    @Column(name = "confirmed_at") public Instant confirmedAt;
    @Column(name = "last_sent_at") public Instant lastSentAt;
    /** The version of the short terms of use the reader was shown at sign-up; null for older sign-ups. */
    @Column(name = "terms_version") public String termsVersion;

    /** Changes after this instant go in the next email: the last one sent, else when the reader confirmed. */
    public Instant changesSince() {
        return lastSentAt != null ? lastSentAt : confirmedAt != null ? confirmedAt : createdAt;
    }
}
