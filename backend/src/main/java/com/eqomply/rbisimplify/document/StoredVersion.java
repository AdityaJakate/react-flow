package com.eqomply.rbisimplify.document;

import java.time.Instant;
import java.time.LocalDate;

/**
 * One row of paragraph_version: one text of one paragraph, with where it sits (chapter, number, place) and who made it.
 * {@code paragraphId}: the stored paragraph it is the text of, null once that paragraph is gone.
 */
public record StoredVersion(long id, long documentId, Long paragraphId, String address, String chapterCode, String chapterName,
                            int chapterSort, String no, String heading, String body, String sha, int sortOrder, String sourceUrl,
                            Instant fetchedAt, LocalDate validFrom, LocalDate validTo, String madeBy, String closedBy) {
    public static final String IMPORT = "import", EDITOR = "editor", AMENDMENT_PREFIX = "amendment:";

    public VersionTimeline.Version timeline() {
        return new VersionTimeline.Version(id, body, validFrom, validTo, madeBy, closedBy);
    }

    /** The amendment's code when an amendment made it, else null. */
    public String amendmentCode() { return amendmentCodeOf(madeBy); }

    public static String amendmentCodeOf(String madeBy) {
        return madeBy != null && madeBy.startsWith(AMENDMENT_PREFIX) ? madeBy.substring(AMENDMENT_PREFIX.length()) : null;
    }

    /** "import", "editor" or "amendment", as the API shows who made a version. */
    public static String madeByKind(String madeBy) {
        if (madeBy == null) return null;
        return madeBy.startsWith(AMENDMENT_PREFIX) ? "amendment" : madeBy;
    }

    public boolean validOn(LocalDate day) { return timeline().validOn(day); }

    public boolean empty() { return timeline().empty(); }
}
