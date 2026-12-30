package com.eqomply.rbisimplify.review;

/**
 * An editor's verdict changed a document's live duties (retired, added, re-cited or reworded one), so what covers its
 * duty sentences may have changed. Published inside the verdict's transaction; {@link DutySentences} scans the document
 * again once it commits.
 */
public record DutiesChanged(long documentId) {}
