package com.eqomply.rbisimplify.document;

import java.time.LocalDate;

/**
 * What a document's status is computed from.
 *
 * @param hasFutureParagraphs some paragraph comes into force after today
 * @param amendedOn           the latest date an amendment that changes it came into force, or null
 */
public record DocumentFacts(String docType, LocalDate effectiveOn, EndKind endKind, LocalDate endedOn,
                            boolean hasFutureParagraphs, LocalDate amendedOn) {

    public DocumentFacts withAmendedOn(LocalDate on) {
        return new DocumentFacts(docType, effectiveOn, endKind, endedOn, hasFutureParagraphs, on);
    }
}
