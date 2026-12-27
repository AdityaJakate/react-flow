package com.eqomply.rbisimplify.document;

import java.time.LocalDate;

/**
 * Whether something had come into force on a day, worked out from the dates we hold. Pure. Used for paragraphs (their
 * own start, else the document's), for change notices and for the amendments that change a document.
 */
public final class InForceOn {
    private InForceOn() {}

    /** When a paragraph comes into force: its own date when it has one, else its document's; null when neither is known. */
    public static LocalDate from(LocalDate paragraphFrom, LocalDate documentFrom) {
        return paragraphFrom != null ? paragraphFrom : documentFrom;
    }

    /**
     * As {@link #from(LocalDate, LocalDate)}, for a paragraph that an amendment inserted ({@code insertedOn}: the earliest
     * date an inserting amendment comes into force, null when none inserted it or none gives a date). The paragraph's own
     * date, when it has one, is the most exact we hold and wins; otherwise it starts no earlier than {@code insertedOn}.
     */
    public static LocalDate from(LocalDate paragraphFrom, LocalDate documentFrom, LocalDate insertedOn) {
        if (paragraphFrom != null || insertedOn == null) return from(paragraphFrom, documentFrom);
        return documentFrom == null || insertedOn.isAfter(documentFrom) ? insertedOn : documentFrom;
    }

    /** True when {@code from} is known and on or before {@code day}. An unknown start (a draft) is never in force. */
    public static boolean on(LocalDate from, LocalDate day) {
        return from != null && !from.isAfter(day);
    }
}
