package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.document.Document;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Something a regulated entity has to do because of a document. In RBI Simplify it is read-only guidance;
 * a compliance module can attach owners, status and evidence to it without changing this table.
 * Its code never changes, so others can point to it.
 */
@Entity
@Table(name = "obligation")
public class Obligation {
    public static final String SOURCE_AI = "ai";
    public static final String SOURCE_EDITOR = "editor";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String code;
    @ManyToOne(optional = false) @JoinColumn(name = "document_id") public Document document;
    public String para;
    public String title;
    public String plain;
    /** RBI's own words from the cited paragraphs. Shown only once {@link #quoteVerified}. */
    public String quote;
    @JdbcTypeCode(SqlTypes.JSON) public List<String> steps = new ArrayList<>();
    @Column(name = "due_on") public LocalDate dueOn;
    @JdbcTypeCode(SqlTypes.JSON) public JsonNode applicability;
    /** Whether {@link #applicability} is the document's own rule or one an editor set for this duty. */
    @Column(name = "applicability_from") public ApplicabilityFrom applicabilityFrom = ApplicabilityFrom.INHERITED;
    @Column(name = "sort_order") public int sortOrder;
    /** "editor" when a person wrote it, "ai" when the AI read it from the document's text. */
    public String source = SOURCE_EDITOR;

    @Column(name = "review_state") public ReviewState reviewState = ReviewState.UNCHECKED;
    @Column(name = "reviewed_by") public String reviewedBy;
    @Column(name = "reviewed_at") public Instant reviewedAt;
    @Column(name = "quote_verified") public boolean quoteVerified;
    /** Our own mapping rather than a duty RBI's text states. */
    public boolean mapping;

    @Column(name = "due_kind") public DueKind dueKind;
    @Column(name = "due_frequency") public DueFrequency dueFrequency;
    @Column(name = "due_within_days") public Integer dueWithinDays;
    @Column(name = "due_event") public String dueEvent;
    @Column(name = "due_text") public String dueText;
    @Column(name = "due_para") public String duePara;
    @Column(name = "effective_from") public LocalDate effectiveFrom;
    @Column(name = "reference_date") public String referenceDate;

    /** What kind of duty this is and who carries it out; {@link #classifiedBy} says who decided. */
    @Column(name = "duty_type") public DutyType dutyType;
    /** {@link DutyFunction} database spellings, in enum order. */
    @JdbcTypeCode(SqlTypes.JSON) public List<String> functions = new ArrayList<>();
    @Column(name = "classified_by") public ClassifiedBy classifiedBy;
    /** Our mapping: RBI has penalised this theme. Kept up to date by {@link ClassificationBackfill}. */
    @Column(name = "penalised_theme") public boolean penalisedTheme;

    /** When the AI due and duty type pass last asked about this obligation, kept or not; null when never asked. */
    @Column(name = "due_ai_checked_at") public Instant dueAiCheckedAt;

    /** Set when a new AI reading of its document no longer finds this duty. */
    @Column(name = "retired_at") public Instant retiredAt;
    /** The document whose ending retired this one. Written only, never read through here, so lazy: /api/view loads every obligation. */
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "retired_by_doc_id") public Document retiredBy;

    public DueRule dueRule() {
        if (dueKind == null) return null;
        return new DueRule(dueKind, dueFrequency, dueWithinDays, dueEvent, dueOn, effectiveFrom, referenceDate, dueText, duePara);
    }

    public void applyDueRule(DueRule r) {
        dueKind = r.kind(); dueFrequency = r.frequency(); dueWithinDays = r.withinDays(); dueEvent = r.event();
        dueOn = r.dueOn(); effectiveFrom = r.effectiveFrom(); referenceDate = r.referenceDate(); dueText = r.text(); duePara = r.para();
    }

    public void markReviewed(boolean reviewed, String by, Instant at) {
        reviewState = reviewed ? ReviewState.REVIEWED : ReviewState.UNCHECKED;
        reviewedBy = reviewed ? by : null;
        reviewedAt = reviewed ? at : null;
    }

    public boolean retired() { return retiredAt != null; }

    /** An editor's rule for who this duty covers; null covers everyone its document covers. */
    public void setApplicabilityByEditor(JsonNode rule) {
        applicability = rule == null || rule.isNull() ? null : rule.deepCopy();
        applicabilityFrom = ApplicabilityFrom.EDITOR;
    }

    /** The duty type and functions, or null before the backfill has sorted this obligation. */
    public DutyClassification classification() {
        return dutyType == null ? null : DutyClassification.parse(dutyType.dbValue(), functions).orElse(null);
    }

    public void classify(DutyClassification c, ClassifiedBy by) {
        dutyType = c.type();
        functions = new ArrayList<>(c.functionValues());
        classifiedBy = by;
    }
}
