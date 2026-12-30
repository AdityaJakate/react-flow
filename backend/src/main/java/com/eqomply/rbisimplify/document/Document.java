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
    /** An editor's note on where the document stands. The status shown to readers is computed from the dates below. */
    public String status;
    /** When it comes into force. Null for drafts. */
    @Column(name = "effective_on") public LocalDate effectiveOn;
    /** When it stopped applying; null with an end kind means the date is not known. */
    @Column(name = "ended_on") public LocalDate endedOn;
    @Column(name = "end_kind") public EndKind endKind;
    /** The document that replaced or repealed it, when there is one. Eager: entities here are read through public fields, which a lazy proxy leaves empty. */
    @ManyToOne @JoinColumn(name = "ended_by_id") public Document endedBy;
    @Column(name = "ended_note") public String endedNote;
    @Column(name = "ended_source_url") public String endedSourceUrl;
    public String addressee;
    public String line;
    public String preamble;
    @Column(name = "source_url") public String sourceUrl;
    @JdbcTypeCode(SqlTypes.JSON) public List<String> summary = new ArrayList<>();
    /** For an AI summary: the paragraph labels each sentence cites, parallel to {@link #summary}; empty for older ones. */
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "summary_citations") public List<List<String>> summaryCitations = new ArrayList<>();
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
    /** RBI's "updated as on" line, read as a date. */
    @Column(name = "updated_as_on_date") public LocalDate updatedAsOnDate;
    /** Where the full text stands: null (not read yet), "Loaded", "Kept editor text", "No text on page" or "Failed". */
    @Column(name = "text_status") public String textStatus;
    @Column(name = "text_fetched_at") public Instant textFetchedAt;
    @Column(name = "text_error") public String textError;
    /** "extract" when the summary lines quote the regulator's own text; null when an editor wrote them. */
    @Column(name = "summary_kind") public String summaryKind;
    /** "pending" while nobody has set who it covers; "text" when it was read from the page; null otherwise. */
    @Column(name = "applicability_from") public String applicabilityFrom;
    /** Where the AI simplification stands: null (not done yet), "Done", "Skipped", "Too long", "Declined" or "Failed". */
    @Column(name = "ai_status") public String aiStatus;
    @Column(name = "ai_at") public Instant aiAt;
    @Column(name = "ai_model") public String aiModel;
    @Column(name = "ai_error") public String aiError;
    @Column(name = "ai_changes") public String aiChanges;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "ai_penalties") public JsonNode aiPenalties = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.arrayNode();
    @Column(name = "created_at", insertable = false, updatable = false) public Instant createdAt;
    @Column(name = "updated_at", insertable = false, updatable = false) public Instant updatedAt;

    @OneToMany(mappedBy = "document", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder") public List<DocumentVersion> versions = new ArrayList<>();
    @OneToMany(mappedBy = "document", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder") public List<Chapter> chapters = new ArrayList<>();
}
