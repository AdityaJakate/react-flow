package com.eqomply.rbisimplify.match;

/** How a document meets a reader's answers. "Partly": it applies, but some of its chapters or obligations don't. */
public enum MatchKind {
    APPLIES, PARTLY, NOT_MATCHED;

    /** The spelling used in the API: applies, partly, not_matched. */
    public String apiValue() { return name().toLowerCase(); }

    public boolean applies() { return this != NOT_MATCHED; }
}
