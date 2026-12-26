package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.document.Dtos.*;
import com.eqomply.rbisimplify.obligation.DueRule;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.SourceTag;

/** Turns entities into the public API's read models. */
public final class DtoMapper {
    private DtoMapper() {}

    static final String QUOTE_TAG_RBI_TEXT = "RBI_TEXT";

    public static DocumentSummary summary(Document d, ComputedStatus status, boolean applies, String reason) {
        return new DocumentSummary(d.code, d.docType, d.title, d.shortTitle, d.refNo, d.issuedOn, d.effectiveText, status.label(),
                d.addressee, d.line, d.sourceUrl, d.actionLabel,
                d.deadlineOn == null ? null : new Deadline(d.deadlineOn, d.deadlineWhat), applies, reason,
                d.listing == null ? null : d.listing.label(), d.listing == null ? null : d.listing.url,
                status.kind().name(), d.status, d.effectiveOn, d.endedOn, ref(d.endedBy), d.endedNote, d.endedSourceUrl,
                d.updatedAsOnDate, status.live());
    }

    public static DocRef ref(Document d) {
        return d == null ? null : new DocRef(d.code, d.title, d.issuedOn);
    }

    public static String shortTitle(Document d) {
        return d.shortTitle != null ? d.shortTitle : d.title;
    }

    /** An unverified quote is never shown as RBI's text, so it is left out. */
    public static ObligationView obligation(Obligation o, boolean documentLive) {
        boolean showQuote = o.quoteVerified && o.quote != null;
        SourceTag tag = SourceTag.of(o);
        return new ObligationView(o.code, o.document.code, shortTitle(o.document), o.para, o.title, o.plain,
                showQuote ? o.quote : null, o.steps, o.priority, o.dueOn, o.source,
                documentLive && !o.retired(), new SourceTagView(tag.kind().name(), tag.reviewedBy(), tag.reviewedAt()),
                showQuote ? QUOTE_TAG_RBI_TEXT : null, due(o.dueRule()), o.retiredAt);
    }

    public static DueRuleView due(DueRule r) {
        if (r == null) return null;
        return new DueRuleView(r.kind().dbValue(), r.frequency() == null ? null : r.frequency().dbValue(), r.withinDays(),
                r.event(), r.dueOn(), r.effectiveFrom(), r.referenceDate(), r.text(), r.para());
    }
}
