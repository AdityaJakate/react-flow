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

    /** The cited clause as readers see it: "Ch IV, 2(1)(b)" or "Para 5.1". */
    public String address;
    /**
     * The exact quoted sentence: offsets into the stored text of paragraph {@link #quotePara}, whose SHA-256 was
     * {@link #quoteSourceSha} when they were taken. With {@link #quoteAnchor} "stored_quote" they are offsets into
     * {@link #quote} itself, because RBI's paragraph text wasn't stored.
     */
    @Column(name = "quote_start") public Integer quoteStart;
    @Column(name = "quote_end") public Integer quoteEnd;
    @Column(name = "quote_para") public String quotePara;
    @Column(name = "quote_source_sha") public String quoteSourceSha;
    @Column(name = "quote_anchor") public String quoteAnchor;
    @Column(name = "anchored_at") public Instant anchoredAt;
    /**
     * The clause of paragraph {@link #quotePara} the quote sits in ({@link ClauseSpans}): its label as RBI prints it
     * ("(1)(b)", "proviso", "Explanation 1") and its offsets into the same stored text as {@link #quoteStart}. Null when
     * the quote is in the paragraph's own words or isn't placed in RBI's text.
     */
    @Column(name = "clause_label") public String clauseLabel;
    @Column(name = "clause_start") public Integer clauseStart;
    @Column(name = "clause_end") public Integer clauseEnd;
    /** The citation fits paragraphs in more than one chapter. */
    @Column(name = "citation_ambiguous") public boolean citationAmbiguous;
    /** An older AI quote in a document whose numbers repeat across chapters: hidden until the re-anchor job places it. */
    @Column(name = "awaiting_reanchor") public boolean awaitingReanchor;

    @Column(name = "check_sentence_found") public Boolean checkSentenceFound;
    @Column(name = "check_facts_match") public Boolean checkFactsMatch;
    @Column(name = "check_meaning_kept") public Boolean checkMeaningKept;
    @Column(name = "check_due_read") public Boolean checkDueRead;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "check_problems") public List<String> checkProblems = new ArrayList<>();
    @Column(name = "checked_at") public Instant checkedAt;

    /** Fields an editor changed ({@link LockedFields}): a later AI reading never overwrites them. */
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "locked_fields") public List<String> lockedFields = new ArrayList<>();
    /** The AI's own title and citation from its last reading, matched against its next reading when an editor changed them. */
    @Column(name = "ai_title") public String aiTitle;
    @Column(name = "ai_para") public String aiPara;
    /**
     * Why it was retired: "rejected", "split" or "merged" (an editor), "amended" (an amendment deleted its paragraph);
     * null when an AI reading or a document's end did.
     */
    @Column(name = "retired_reason") public String retiredReason;
    /** The codes that replace a split or merged duty. */
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "replaced_by") public List<String> replacedBy = new ArrayList<>();
    /**
     * Why a checked duty went back to the queue: second_check_failed, audit_failed, batch_reopened, rbi_text_changed,
     * amendment_applied or definition_changed.
     */
    @Column(name = "reopened_reason") public String reopenedReason;

    /** "pending" while a second editor has to check the last verdict ({@link #secondCheckReason} says which kind). */
    @Column(name = "second_check") public String secondCheck;
    @Column(name = "second_check_reason") public String secondCheckReason;
    /** Who made the verdict that waits, and when: the second check must be someone else. */
    @Column(name = "second_check_from") public String secondCheckFrom;
    @Column(name = "second_check_at") public Instant secondCheckAt;

    /**
     * Who RBI's sentence makes do it ({@link BearerRules}): entity, rbi, customer, auditor or other_body. Only the
     * entity's duties are in the register; {@link #bearerFrom} says who set it (rules, ai, editor; null before it was read).
     */
    public String bearer = BearerRules.ENTITY;
    @Column(name = "bearer_from") public String bearerFrom;

    /** The three dates ({@link InForceDates}): the document's issue date, when the duty applies from, and its first due date. */
    @Column(name = "issued_on") public LocalDate issuedOn;
    @Column(name = "in_force_from") public LocalDate inForceFrom;
    @Column(name = "first_due_on") public LocalDate firstDueOn;

    /** The AI checker's latest answer: supports, partly or does_not_support; null when never asked. */
    @Column(name = "ai_check") public String aiCheck;
    @Column(name = "ai_check_at") public Instant aiCheckAt;

    public static final String SECOND_CHECK_PENDING = "pending";
    public static final String RETIRED_REJECTED = "rejected", RETIRED_SPLIT = "split", RETIRED_MERGED = "merged";
    /** Retired because an amendment deleted its paragraph ({@code retiredAt} is when that was applied here). */
    public static final String RETIRED_AMENDED = "amended";
    /** Why a checked duty went back when RBI's text changed: a new reading of RBI's page, or an amendment. */
    public static final String REOPENED_RBI_TEXT_CHANGED = "rbi_text_changed", REOPENED_AMENDMENT_APPLIED = "amendment_applied";
    /** Why a checked duty went back when RBI changed the definition of a term it uses (E5). */
    public static final String REOPENED_DEFINITION_CHANGED = "definition_changed";

    /** True for the reasons RBI's text changing gives. */
    public static boolean textChangedReason(String reopenedReason) {
        return REOPENED_RBI_TEXT_CHANGED.equals(reopenedReason) || REOPENED_AMENDMENT_APPLIED.equals(reopenedReason);
    }
    public static final String AI_CHECK_SUPPORTS = "supports", AI_CHECK_PARTLY = "partly", AI_CHECK_DOES_NOT_SUPPORT = "does_not_support";

    /** Column sizes of address and quote_para (V52). */
    public static final int ADDRESS_MAX = 80, QUOTE_PARA_MAX = 60;
    /** Column size of clause_label (V71). */
    public static final int CLAUSE_LABEL_MAX = 60;

    static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    public static final String ANCHOR_PARAGRAPH = "paragraph";
    public static final String ANCHOR_STORED_QUOTE = "stored_quote";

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

    /** Marks it checked by {@code by}, or back to "to check"; going back also ends any wait for a second check. */
    public void markReviewed(boolean reviewed, String by, Instant at) {
        reviewState = reviewed ? ReviewState.REVIEWED : ReviewState.UNCHECKED;
        reviewedBy = reviewed ? by : null;
        reviewedAt = reviewed ? at : null;
        if (!reviewed) clearSecondCheck();
    }

    public boolean secondCheckPending() { return SECOND_CHECK_PENDING.equals(secondCheck); }

    /** Waits for another editor than {@code from} to check the verdict of kind {@code reason}. */
    public void awaitSecondCheck(String reason, String from, Instant at) {
        secondCheck = SECOND_CHECK_PENDING; secondCheckReason = reason; secondCheckFrom = from; secondCheckAt = at;
    }

    public void clearSecondCheck() {
        secondCheck = null; secondCheckReason = null; secondCheckFrom = null; secondCheckAt = null;
    }

    /** True when an editor changed this field ({@link LockedFields} names). */
    public boolean locked(String field) { return lockedFields != null && lockedFields.contains(field); }

    /** The AI checker said its sentence doesn't fully support it. */
    public boolean aiCheckerDoubts() {
        return AI_CHECK_PARTLY.equals(aiCheck) || AI_CHECK_DOES_NOT_SUPPORT.equals(aiCheck);
    }

    public boolean retired() { return retiredAt != null; }

    /** The regulated entity must do it, so it is in the register; another bearer's duty is kept but left out. */
    public boolean entityDuty() { return bearer == null || BearerRules.ENTITY.equals(bearer); }

    /**
     * In the entity's register: the entity's duty, or one whose verdict waits for a second check. An editor's change of
     * who must do it waits for another editor, so the duty stays in the register (labelled) until that check passes, as
     * a high-risk reject does.
     */
    public boolean inEntityRegister() { return entityDuty() || secondCheckPending(); }

    /** The automatic checks as last worked out. */
    public DutyChecks checks() {
        return new DutyChecks(checkSentenceFound, checkFactsMatch, checkMeaningKept, checkDueRead,
                checkProblems == null ? List.of() : checkProblems);
    }

    public void applyChecks(DutyChecks c, Instant at) {
        checkSentenceFound = c.sentenceFound(); checkFactsMatch = c.factsMatch(); checkMeaningKept = c.meaningKept();
        checkDueRead = c.dueRead(); checkProblems = new ArrayList<>(c.problems()); checkedAt = at;
    }

    /**
     * Passed every automatic check and nothing holds its quote back. The AI checker can only lower this: a "partly" or
     * "does not support" answer makes it an AI draft again.
     */
    public boolean autoChecked() {
        return checks().allPassed() && !awaitingReanchor && !citationAmbiguous && !aiCheckerDoubts();
    }

    /**
     * The quoted sentence: the whole {@link #quote}, or for a quote placed inside itself (RBI's text not stored) the
     * part between its offsets.
     */
    public String quoteSentence() {
        if (quote == null) return null;
        if (ANCHOR_STORED_QUOTE.equals(quoteAnchor) && quoteStart != null && quoteEnd != null && quoteEnd <= quote.length()
                && quoteSourceSha != null && quoteSourceSha.equals(QuoteSpan.sha(quote))) return quote.substring(quoteStart, quoteEnd);
        return quote;
    }

    /** Applies where a quote was placed ({@link QuoteAnchor}); the quote itself changes only when placed in RBI's text. */
    public void applyAnchor(QuoteAnchor.Anchor a, Instant at) {
        citationAmbiguous = a.outcome() == QuoteAnchor.Outcome.AMBIGUOUS;
        if (a.address() != null) address = cut(a.address(), ADDRESS_MAX);
        if (!a.placed()) {
            quoteStart = null; quoteEnd = null; quotePara = null; quoteSourceSha = null; quoteAnchor = null;
            clearClause();
            return;
        }
        boolean inParagraph = a.outcome() == QuoteAnchor.Outcome.PARAGRAPH;
        if (inParagraph && a.quote() != null) quote = a.quote();
        quoteStart = a.span() == null ? null : a.span().start();
        quoteEnd = a.span() == null ? null : a.span().end();
        quotePara = cut(a.quotePara(), QUOTE_PARA_MAX);
        quoteSourceSha = a.sha();
        quoteAnchor = inParagraph ? ANCHOR_PARAGRAPH : ANCHOR_STORED_QUOTE;
        setClause(inParagraph ? a.clause() : null);
        anchoredAt = at;
        if (inParagraph) awaitingReanchor = false;
    }

    /** The clause the quote sits in, or none. */
    public void setClause(ClauseSpans.ClauseSpan c) {
        if (c == null || c.label() == null || c.label().length() > CLAUSE_LABEL_MAX) { clearClause(); return; }
        clauseLabel = c.label(); clauseStart = c.start(); clauseEnd = c.end();
    }

    public void clearClause() { clauseLabel = null; clauseStart = null; clauseEnd = null; }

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
