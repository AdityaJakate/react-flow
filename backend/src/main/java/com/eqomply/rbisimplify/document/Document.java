package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.regulator.Regulator;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Any regulatory document: act, master direction, circular, amendment, notification, draft or withdrawn text. */
@Entity
@Table(name = "document")
public class Document {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "regulator_id") public Regulator regulator;
    public String code;
    @Column(name = "doc_type") public String docType;
    public String title;
    @Column(name = "short_title") public String shortTitle;
    @Column(name = "ref_no") public String refNo;
    @Column(name = "issued_on") public LocalDate issuedOn;
    @Column(name = "effective_text") public String effectiveText;
    public String status;
    public String addressee;
    public String line;
    public String preamble;
    @Column(name = "source_url") public String sourceUrl;
    @JdbcTypeCode(SqlTypes.JSON) public List<String> summary = new ArrayList<>();
    @Column(name = "action_label") public String actionLabel;
    @JdbcTypeCode(SqlTypes.JSON) public JsonNode applicability;
    public String reason;
    @Column(name = "not_reason") public String notReason;
    @JdbcTypeCode(SqlTypes.JSON) public List<String> todos = new ArrayList<>();
    @Column(name = "deadline_on") public LocalDate deadlineOn;
    @Column(name = "deadline_what") public String deadlineWhat;
    public boolean published = true;
    /** The regulator's own id for this document, e.g. the id in an RBI Master Direction link. */
    @Column(name = "external_id") public String externalId;
    @ManyToOne @JoinColumn(name = "listing_id") public SourceListing listing;
    @Column(name = "updated_as_on") public String updatedAsOn;
    @Column(name = "created_at", insertable = false, updatable = false) public Instant createdAt;
    @Column(name = "updated_at", insertable = false, updatable = false) public Instant updatedAt;

    @OneToMany(mappedBy = "document", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder") public List<DocumentVersion> versions = new ArrayList<>();
    @OneToMany(mappedBy = "document", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder") public List<Chapter> chapters = new ArrayList<>();
}
