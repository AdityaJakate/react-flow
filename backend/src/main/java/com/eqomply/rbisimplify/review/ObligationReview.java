package com.eqomply.rbisimplify.review;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * One verdict in a duty's review record. Written once and never changed: the table refuses updates, and taking a
 * verdict back adds a row of its own.
 */
@Entity
@Immutable
@Table(name = "obligation_review")
public class ObligationReview {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(name = "obligation_code") public String obligationCode;
    public String verdict;
    @Column(name = "reason_code") public String reasonCode;
    public String note;
    public String actor;
    public Instant at;
    /** SHA-256 of RBI's text the editor was shown, and of the AI line. */
    @Column(name = "text_sha") public String textSha;
    @Column(name = "ai_line_sha") public String aiLineSha;
    /** {"field": {"before": "...", "after": "..."}}. */
    @JdbcTypeCode(SqlTypes.JSON) public JsonNode changes;
    /** The duties a split made, or a merge retired. */
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "related_codes") public List<String> relatedCodes = new ArrayList<>();
    @Column(name = "batch_id") public String batchId;
}
