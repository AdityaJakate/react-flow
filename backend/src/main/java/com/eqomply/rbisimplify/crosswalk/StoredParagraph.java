package com.eqomply.rbisimplify.crosswalk;

/** One paragraph of RBI's text as the import stores it: its number, heading and body (table rows as "a | b | c" lines). */
public record StoredParagraph(String no, String heading, String body) {}
