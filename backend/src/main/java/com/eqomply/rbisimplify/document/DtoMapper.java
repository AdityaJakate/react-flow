package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.common.DbValued;
import com.eqomply.rbisimplify.document.Dtos.*;
import com.eqomply.rbisimplify.match.DocumentMatch;
import com.eqomply.rbisimplify.match.ProfileMatch;
import com.eqomply.rbisimplify.obligation.DueFrequency;
import com.eqomply.rbisimplify.obligation.DueKind;
import com.eqomply.rbisimplify.obligation.DueRule;
import com.eqomply.rbisimplify.obligation.DueRuleParser;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.SourceTag;

import java.time.LocalDate;

/** Turns entities into the public API's read models. */
public final class DtoMapper {
    private DtoMapper() {}

    static final String QUOTE_TAG_RBI_TEXT = "RBI_TEXT";
    public static final String NOT_MATCHED_REASON = "Not matched by your answers. Check RBI's page if you are unsure.";

    /** Without a profile ({@code profile} null) the summary carries no verdict, reason or match. */
    public static DocumentSummary summary(Document d, ComputedStatus status, ProfileMatch profile, DocumentMatch match) {
        boolean applies = match != null && match.applies();
        String reason = profile == null ? null : applies ? d.reason : d.notReason != null ? d.notReason : NOT_MATCHED_REASON;
        return new DocumentSummary(d.code, d.docType, d.title, d.shortTitle, d.refNo, d.issuedOn, d.effectiveText, status.label(),
                d.addressee, d.line, d.sourceUrl, d.actionLabel,
                d.deadlineOn == null ? null : new Deadline(d.deadlineOn, d.deadlineWhat), applies, reason,
                d.listing == null ? null : d.listing.label(), d.listing == null ? null : d.listing.url,
                status.kind().name(), d.status, d.effectiveOn, d.endedOn, ref(d.endedBy), d.endedNote, d.endedSourceUrl,
                d.updatedAsOnDate, status.live(),
                match == null ? null : match.kind().apiValue(), match == null ? null : profile.reasons(match),
                d.createdAt, commentBy(d));
    }

    static final String DRAFT_TYPE = "Draft";

    /** A draft's deadline is the date comments are due by. */
    static LocalDate commentBy(Document d) {
        return DRAFT_TYPE.equals(d.docType) ? d.deadlineOn : null;
    }

    public static DocRef ref(Document d) {
        return d == null ? null : new DocRef(d.code, d.title, d.issuedOn);
    }

    public static String shortTitle(Document d) {
        return d.shortTitle != null ? d.shortTitle : d.title;
    }

    /**
     * An unverified quote is never shown as RBI's text, so it is left out; so is one whose citation fits several
     * chapters or that waits for the re-anchor job.
     */
    public static ObligationView obligation(Obligation o, boolean documentLive) {
        return obligation(o, documentLive, null);
    }

    /** As {@link #obligation(Obligation, boolean)}, with where the duty went when it stopped applying (null: not known or still applies). */
    public static ObligationView obligation(Obligation o, boolean documentLive, SuccessorView successor) {
        boolean showQuote = showsQuote(o);
        SourceTag tag = SourceTag.of(o);
        return new ObligationView(o.code, o.document.code, shortTitle(o.document), o.para, o.title, o.plain,
                showQuote ? o.quote : null, o.steps, o.dueOn, o.source,
                documentLive && !o.retired(), SourceTagView.of(tag),
                showQuote ? QUOTE_TAG_RBI_TEXT : null, due(o.dueRule()), o.retiredAt,
                dbValue(o.dutyType), o.functions, dbValue(o.classifiedBy), o.penalisedTheme, dbValue(o.applicabilityFrom),
                o.address, checks(o), o.bearer == null ? "entity" : o.bearer, o.issuedOn != null ? o.issuedOn : o.document.issuedOn,
                o.inForceFrom, o.firstDueOn, o.reopenedReason, successor);
    }

    /** Whether readers see the quote: checked against RBI's text, and not held back for a fresh placing. */
    public static boolean showsQuote(Obligation o) {
        return o.quoteVerified && o.quote != null && !o.awaitingReanchor && !o.citationAmbiguous;
    }

    /** The automatic checks of an AI duty; null for any other. */
    public static ChecksView checks(Obligation o) {
        if (!Obligation.SOURCE_AI.equals(o.source)) return null;
        var c = o.checks();
        return new ChecksView(c.sentenceFound(), c.factsMatch(), c.meaningKept(), c.dueRead(), c.problems());
    }

    public static String dbValue(DbValued v) {
        return v == null ? null : v.dbValue();
    }

    public static DueRuleView due(DueRule r) {
        if (r == null) return null;
        return new DueRuleView(r.kind().dbValue(), r.frequency() == null ? null : r.frequency().dbValue(), r.withinDays(),
                r.event(), r.dueOn(), r.effectiveFrom(), r.referenceDate(), r.text(), r.para());
    }

    /** The inverse of {@link #due}: a due rule back from its API form. */
    public static DueRule rule(DueRuleView v) {
        if (v == null) return null;
        return new DueRule(DbValued.fromDb(DueKind.class, v.kind()), DbValued.fromDb(DueFrequency.class, v.frequency()),
                v.withinDays(), v.event(), v.dueOn(), v.effectiveFrom(), v.referenceDate(), v.text(), v.para());
    }

    /** A source tag back from its API form. */
    public static SourceTag tag(SourceTagView v) {
        return new SourceTag(SourceTag.Kind.valueOf(v.kind()), v.reviewedBy(), v.reviewedAt(), v.address(), v.secondCheckReason());
    }

    /**
     * The obligation's due rule, or one made from the older fields when it has none (undated at its first cited
     * paragraph), as the frontend's dueRuleOf does.
     */
    public static DueRule dueRuleOf(ObligationView o) {
        DueRule r = rule(o.due());
        if (r != null) return r;
        DueRule base = o.dueOn() != null ? DueRule.fixed(o.dueOn()) : DueRule.undated();
        return base.withSource(null, DueRuleParser.firstPara(o.para()), null);
    }
}
