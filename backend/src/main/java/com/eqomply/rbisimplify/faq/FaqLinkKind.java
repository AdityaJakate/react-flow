package com.eqomply.rbisimplify.faq;

import com.eqomply.rbisimplify.common.DbValued;

/** How an FAQ question is tied to a document, as stored in faq_link.link_kind, with the source tag the reader shows. */
public enum FaqLinkKind implements DbValued {
    /** RBI's FAQ itself names the Direction (by link, title or reference number), and the paragraph when it gives one. */
    RBI_CITES("rbi_cites", "RBI text"),
    /** We matched the question to the Direction by its title words only. */
    OUR_MAPPING("our_mapping", "Our mapping");

    private final String dbValue;
    private final String label;

    FaqLinkKind(String dbValue, String label) { this.dbValue = dbValue; this.label = label; }

    @Override
    public String dbValue() { return dbValue; }

    public String label() { return label; }

    public static FaqLinkKind fromDb(String value) { return DbValued.fromDb(FaqLinkKind.class, value); }
}
