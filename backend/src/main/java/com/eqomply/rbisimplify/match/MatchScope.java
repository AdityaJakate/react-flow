package com.eqomply.rbisimplify.match;

/** Whose rule a condition belongs to. */
public enum MatchScope {
    DOCUMENT, CHAPTER, OBLIGATION;

    public String apiValue() { return name().toLowerCase(); }
}
