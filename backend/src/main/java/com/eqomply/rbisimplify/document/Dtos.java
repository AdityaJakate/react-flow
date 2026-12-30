package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.faq.FaqDtos;
import com.eqomply.rbisimplify.obligation.SummaryCheck;
import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Read models returned by the public API. Null fields are left out of the JSON. */
public final class Dtos {
    private Dtos() {}

    public record Deadline(LocalDate on, String what) {}

    /** A short pointer to another document. */
    public record DocRef(String code, String title, LocalDate issuedOn) {}

    /**
     * {@code status} is the computed label ("In force from 1 Jan 2027"); {@code statusKind} its {@link DocumentStatus}
     * name; {@code statusNote} the editor's free-text note that used to be the status. {@code live} says whether the
     * document's obligations count in the register. {@code addedAt}: when it was added here. {@code commentBy}: the
     * comment deadline of a draft, when known.
     */
    public record DocumentSummary(String code, String type, String title, String shortTitle, String refNo, LocalDate issuedOn,
                                  String effective, String status, String addressee, String line, String sourceUrl,
                                  String action, Deadline deadline, boolean applies, String reason,
                                  String source, String sourceListUrl,
                                  String statusKind, String statusNote, LocalDate effectiveOn, LocalDate endedOn, DocRef endedBy,
                                  String endedNote, String endedSourceUrl, LocalDate updatedAsOn, boolean live,
                                  String match, List<MatchReason> matchReasons, Instant addedAt, LocalDate commentBy) {}

    /**
     * One condition of an applicability rule, worded for readers: the setup question, the reader's answer and what the
     * rule needs. {@code scope}: document, chapter or obligation (whose rule it is).
     */
    public record MatchReason(String attr, String question, String yourAnswer, String ruleNeeds, boolean met, String scope) {}

    /** A profile answer as a reader gave it, with its question. {@code answer} null means not answered. */
    public record ProfileAnswer(String attr, String question, String answer) {}

    /** When an obligation is due. {@code kind} and {@code frequency} are the database spellings ("fixed", "half_yearly"). */
    public record DueRuleView(String kind, String frequency, Integer withinDays, String event, LocalDate dueOn,
                              LocalDate effectiveFrom, String referenceDate, String text, String para) {}

    /**
     * Where an obligation's words come from: RBI_TEXT, AI_UNCHECKED, AUTO_CHECKED (passed every automatic check, not
     * read by a person), REVIEWED (with who, when and the clause address, e.g. "Para 5.2(b)"), SECOND_CHECK_PENDING
     * (an editor's verdict waiting for a second editor; {@code secondCheckReason} says which: "edit", "reject",
     * "high_risk_accept", "high_risk_edit", "high_risk_add") or OUR_MAPPING.
     */
    public record SourceTagView(String kind, String reviewedBy, Instant reviewedAt, String address, String secondCheckReason) {
        public SourceTagView(String kind, String reviewedBy, Instant reviewedAt) { this(kind, reviewedBy, reviewedAt, null, null); }

        public SourceTagView(String kind, String reviewedBy, Instant reviewedAt, String address) {
            this(kind, reviewedBy, reviewedAt, address, null);
        }

        public static SourceTagView of(com.eqomply.rbisimplify.obligation.SourceTag t) {
            return new SourceTagView(t.kind().name(), t.reviewedBy(), t.reviewedAt(), t.address(), t.secondCheckReason());
        }
    }

    /**
     * The automatic checks on an AI duty, each true, false or null (can't check: RBI's text isn't stored):
     * the exact sentence was found, the figures match, the meaning words are kept, the due wording was read.
     * {@code problems}: one plain line each, e.g. "Meaning word dropped: provided that".
     */
    public record ChecksView(Boolean sentenceFound, Boolean factsMatch, Boolean meaningKept, Boolean dueRead, List<String> problems) {}

    /**
     * {@code quote} is present only when it was found word for word in the cited paragraphs, and then
     * {@code quoteTag} is "RBI_TEXT". {@code live} is false when its document no longer applies or it was retired.
     * {@code dutyType}, {@code functions} and {@code classifiedBy} are database spellings ("board_approval", "itsc_ciso",
     * "rules"); {@code penalisedTheme} is our mapping that RBI has penalised this theme. {@code applicabilityFrom}:
     * "inherited" (the document's rule) or "editor" (set for this duty by an editor). {@code address}: the cited clause,
     * "Ch IV, 2(1)(b)" or "Para 5.1". {@code checks}: the automatic checks, for AI duties only (null otherwise).
     * {@code terms}: the defined terms it uses (document detail only; null elsewhere); {@code carveOut}: a sentence of
     * RBI's that may narrow who it covers, or that an editor confirmed does (null: none, or an editor turned it down).
     */
    public record ObligationView(String code, String documentCode, String documentTitle, String para, String title, String plain,
                                 String quote, List<String> steps, LocalDate dueOn, String source,
                                 boolean live, SourceTagView sourceTag, String quoteTag, DueRuleView due, Instant retiredAt,
                                 String dutyType, List<String> functions, String classifiedBy, boolean penalisedTheme,
                                 String applicabilityFrom, String address, ChecksView checks, String bearer, LocalDate issuedOn,
                                 LocalDate inForceFrom, LocalDate firstDueOn, String reopenedReason, SuccessorView successor,
                                 List<TermRef> terms, CarveOutView carveOut) {
        public ObligationView(String code, String documentCode, String documentTitle, String para, String title, String plain,
                              String quote, List<String> steps, LocalDate dueOn, String source,
                              boolean live, SourceTagView sourceTag, String quoteTag, DueRuleView due, Instant retiredAt,
                              String dutyType, List<String> functions, String classifiedBy, boolean penalisedTheme,
                              String applicabilityFrom, String address, ChecksView checks, String bearer, LocalDate issuedOn,
                              LocalDate inForceFrom, LocalDate firstDueOn, String reopenedReason, SuccessorView successor) {
            this(code, documentCode, documentTitle, para, title, plain, quote, steps, dueOn, source, live, sourceTag, quoteTag, due,
                    retiredAt, dutyType, functions, classifiedBy, penalisedTheme, applicabilityFrom, address, checks, bearer, issuedOn,
                    inForceFrom, firstDueOn, reopenedReason, successor, null, null);
        }

        /** Without why it went back to check and where it went: neither known. */
        public ObligationView(String code, String documentCode, String documentTitle, String para, String title, String plain,
                              String quote, List<String> steps, LocalDate dueOn, String source,
                              boolean live, SourceTagView sourceTag, String quoteTag, DueRuleView due, Instant retiredAt,
                              String dutyType, List<String> functions, String classifiedBy, boolean penalisedTheme,
                              String applicabilityFrom, String address, ChecksView checks, String bearer, LocalDate issuedOn,
                              LocalDate inForceFrom, LocalDate firstDueOn) {
            this(code, documentCode, documentTitle, para, title, plain, quote, steps, dueOn, source, live, sourceTag, quoteTag, due,
                    retiredAt, dutyType, functions, classifiedBy, penalisedTheme, applicabilityFrom, address, checks, bearer, issuedOn,
                    inForceFrom, firstDueOn, null, null);
        }

        /** Without the bearer and the three dates: the entity's duty, dates not read. */
        public ObligationView(String code, String documentCode, String documentTitle, String para, String title, String plain,
                              String quote, List<String> steps, LocalDate dueOn, String source,
                              boolean live, SourceTagView sourceTag, String quoteTag, DueRuleView due, Instant retiredAt,
                              String dutyType, List<String> functions, String classifiedBy, boolean penalisedTheme,
                              String applicabilityFrom, String address, ChecksView checks) {
            this(code, documentCode, documentTitle, para, title, plain, quote, steps, dueOn, source, live, sourceTag, quoteTag, due,
                    retiredAt, dutyType, functions, classifiedBy, penalisedTheme, applicabilityFrom, address, checks, null, null, null, null,
                    null, null);
        }

        /** Without the clause address and checks, for lines that have neither. */
        public ObligationView(String code, String documentCode, String documentTitle, String para, String title, String plain,
                              String quote, List<String> steps, LocalDate dueOn, String source,
                              boolean live, SourceTagView sourceTag, String quoteTag, DueRuleView due, Instant retiredAt,
                              String dutyType, List<String> functions, String classifiedBy, boolean penalisedTheme,
                              String applicabilityFrom) {
            this(code, documentCode, documentTitle, para, title, plain, quote, steps, dueOn, source, live, sourceTag, quoteTag, due,
                    retiredAt, dutyType, functions, classifiedBy, penalisedTheme, applicabilityFrom, null, null, null, null, null, null,
                    null, null);
        }

        /** The same view with where the duty went. */
        public ObligationView withSuccessor(SuccessorView s) {
            return new ObligationView(code, documentCode, documentTitle, para, title, plain, quote, steps, dueOn, source, live, sourceTag,
                    quoteTag, due, retiredAt, dutyType, functions, classifiedBy, penalisedTheme, applicabilityFrom, address, checks, bearer,
                    issuedOn, inForceFrom, firstDueOn, reopenedReason, s, terms, carveOut);
        }

        /** The same view with the defined terms it uses (null: not sent) and its carve-out (null: none). */
        public ObligationView with(List<TermRef> t, CarveOutView c) {
            return new ObligationView(code, documentCode, documentTitle, para, title, plain, quote, steps, dueOn, source, live, sourceTag,
                    quoteTag, due, retiredAt, dutyType, functions, classifiedBy, penalisedTheme, applicabilityFrom, address, checks, bearer,
                    issuedOn, inForceFrom, firstDueOn, reopenedReason, successor, t, c);
        }
    }

    /**
     * A term RBI's text defines (E5): the term, where it is defined as readers see it ("Ch I, 3(1)(iv)") and the first
     * 300 characters of the definition, in RBI's words.
     */
    public record TermRef(String term, String address, String text) {}

    /**
     * A sentence of RBI's that narrows who a duty covers (E7). {@code address}: where it is, as readers see it ("Para 5.1
     * proviso"); {@code entityTypes}: who it names, as readers see them ("Upper Layer NBFCs"); {@code kind}: "only" (it
     * covers only those) or "excludes" (it covers everyone but those); {@code confirmed}: an editor confirmed it, so the
     * register now uses it; {@code line}: the server's sentence for it ("Covers only Upper Layer NBFCs, as Para 5.1 says",
     * "Doesn't cover Base Layer NBFCs, as Para 5.1 says", or "Who it covers may be narrower: see Para 5.1").
     */
    public record CarveOutView(String address, List<String> entityTypes, String kind, boolean confirmed, String line) {}

    /** The clause of the quoted paragraph a duty's quote sits in (E1): its label and offsets, as quoteStart and quoteEnd. */
    public record ClauseView(String label, Integer start, Integer end) {}

    /**
     * Where a duty went when it stopped applying. {@code kind}: carried_into, changed_in, dropped_by_rbi or unknown;
     * {@code code} and the rest name the successor duty (carried_into and changed_in only); {@code on}: the day it
     * stopped applying; {@code decidedBy}: rules or editor; {@code line}: ready to show, "Carried into FRM-021".
     */
    public record SuccessorView(String kind, String code, String title, String documentCode, String documentTitle, LocalDate on,
                                String decidedBy, String note, String line) {}

    /** A date when rules take effect: an obligation that only says "apply these from ...", or a document starting later. */
    public record TakesEffectEvent(String documentCode, String documentTitle, String obligationCode, String title, LocalDate on) {}

    /**
     * A consequence of not complying, as the document's own text states it, read by AI. {@code kind}: "direction_power"
     * when the note only names the sections the document is issued under (shown as "What the text says", never as the
     * penalty section), else "consequence".
     */
    public record PenaltyNote(String text, List<String> paras, String kind) {}

    public record PenaltyView(String code, LocalDate orderDate, LocalDate pressDate, String pressUrl, String entityName,
                              BigDecimal amountLakh, String finding, String documentCode, String documentTitle, String para,
                              String ruleNote, List<String> steps) {}

    public record View(String entityType, String entityTypeName, boolean loaded, List<DocumentSummary> documents,
                       List<ObligationView> obligations, List<PenaltyView> penalties, List<TakesEffectEvent> events) {}

    public record VersionView(String label, String dated, String note, boolean current) {}

    /**
     * {@code notices}: the documents that change this paragraph, soonest first; null (left out) when there are none.
     * {@code inForceFrom}: the paragraph's own start, else its document's (null for drafts); {@code inForceOnDate}: that
     * start is on or before the day the detail was worked out for (see {@link AsOnView}).
     */
    public record ParagraphView(String no, String heading, String text, String plain, String note, JsonNode history,
                                List<String> refs, String changeLabel, List<ParagraphNotice> notices,
                                LocalDate inForceFrom, boolean inForceOnDate, String address, VersionInfo version,
                                ChangedSince changedSince, LocalDate deletedOn) {
        public ParagraphView(String no, String heading, String text, String plain, String note, JsonNode history,
                             List<String> refs, String changeLabel, List<ParagraphNotice> notices,
                             LocalDate inForceFrom, boolean inForceOnDate) {
            this(no, heading, text, plain, note, history, refs, changeLabel, notices, inForceFrom, inForceOnDate, null, null, null, null);
        }
    }

    /**
     * The version a paragraph view shows. {@code madeBy}: import, editor or amendment (then {@code amendmentCode} and
     * {@code amendmentTitle} name it); {@code validTo}: only in the as-on view, for a version that later changed;
     * {@code versions}: how many versions the paragraph has in all.
     */
    public record VersionInfo(LocalDate validFrom, LocalDate validTo, String madeBy, String amendmentCode, String amendmentTitle,
                              int versions) {}

    /**
     * In the as-on view, the first change after the day worked out for. {@code kind}: changed or deleted; {@code by}:
     * amendment (with its code and title) or import.
     */
    public record ChangedSince(LocalDate on, String kind, String by, String amendmentCode, String amendmentTitle) {}

    /** One paragraph's versions, oldest first (GET /api/documents/{code}/paragraphs/history). */
    public record ParagraphHistory(String document, String address, String no, List<HistoryVersion> versions) {}

    public record HistoryVersion(LocalDate validFrom, LocalDate validTo, String madeBy, String amendmentCode, String amendmentTitle,
                                 String text, String sha, String sourceUrl, Instant fetchedAt) {}

    /**
     * A document that changes a paragraph. {@code kind}: Changed, Inserted, Deleted or Repealed. {@code effectiveOn}: when
     * that change is in force, null when not known. {@code statusKind}: the changing document's computed status.
     * {@code inForceOnDate}: {@code effectiveOn} is known and on or before the day worked out for.
     */
    public record ParagraphNotice(String documentCode, String title, LocalDate effectiveOn, String statusKind, String kind,
                                  boolean inForceOnDate) {}

    public record ChapterView(String code, String name, String ruleLabel, List<ParagraphView> paragraphs) {}

    /**
     * {@code status} is the linked document's computed label, {@code statusKind} its {@link DocumentStatus} name, both as on
     * the day worked out for. {@code effectiveOn}: the linked document's own effective date.
     */
    public record LinkView(String relation, String direction, String code, String type, String title, LocalDate issuedOn, String status,
                           String statusKind, LocalDate effectiveOn) {}

    /**
     * The day a document's detail was worked out for, and the documents that change it, split by whether they were in
     * force on that day (effective on or before it) or not yet (later, or no date, as for drafts).
     */
    public record AsOnView(LocalDate date, boolean isToday, String note, List<LinkView> amendmentsInForce,
                           List<LinkView> amendmentsNotYet, boolean textAsOn, int changedSince, int deletedSince, int insertedSince,
                           LocalDate textFrom) {
        public AsOnView(LocalDate date, boolean isToday, String note, List<LinkView> amendmentsInForce, List<LinkView> amendmentsNotYet) {
            this(date, isToday, note, amendmentsInForce, amendmentsNotYet, false, 0, 0, 0, null);
        }

        /** The same day, with what the as-on text says about the paragraphs. */
        public AsOnView withText(boolean textAsOn, int changed, int deleted, int inserted, LocalDate from) {
            return new AsOnView(date, isToday, note, amendmentsInForce, amendmentsNotYet, textAsOn, changed, deleted, inserted, from);
        }
    }

    public record ComparisonRowView(String para, String kind, String oldText, String newText, String note) {}

    public record ComparisonView(String oldLabel, String newLabel, String line, List<ComparisonRowView> rows) {}

    /**
     * A change to the register that a document caused. {@code kind}: added, changed, retired or reviewed.
     * {@code fields}: for "changed", {"title": {"old": "...", "new": "..."}, ...}.
     */
    public record ChangeView(String obligationCode, String obligationTitle, String kind, LocalDate effectiveFrom,
                             Instant changedAt, JsonNode fields) {}

    /** A register change from the site-wide feed: a {@link ChangeView} with the document that caused it (short title). */
    public record SiteChangeView(String obligationCode, String obligationTitle, String kind, LocalDate effectiveFrom,
                                 Instant changedAt, JsonNode fields, String documentCode, String documentTitle) {}

    public record DocumentDetail(DocumentSummary document, String preamble, List<String> summary, String summaryKind, List<String> todos,
                                 List<VersionView> versions, List<ChapterView> chapters, List<LinkView> links,
                                 ComparisonView comparison, List<ObligationView> obligations, List<PenaltyView> penalties,
                                 String whatChanged, List<PenaltyNote> penaltyNotes, String aiModel, List<ChangeView> changes,
                                 LocalDate textReadOn, AsOnView asOn, FaqDtos.DocumentFaqs faqs,
                                 List<List<String>> summaryCitations, SummaryCheck summaryCheck,
                                 List<ObligationView> retiredObligations) {}

    public record SearchHit(String documentCode, String documentTitle, String para, String heading, String snippet, double rank) {}
}
