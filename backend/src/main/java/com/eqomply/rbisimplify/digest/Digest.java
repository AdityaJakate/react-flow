package com.eqomply.rbisimplify.digest;

import java.time.LocalDate;
import java.util.List;

/**
 * One week's email for one reader, before it is worded: what changed in their register, and what falls due soon.
 *
 * @param changesCut true when there were more changes than the feed returns, so the list is not complete
 * @param dueMore    how many more duties fall due in the window than are listed
 * @param dueNew     how many of the duties in the window were not in it when the last email went
 * @param dueLeftOut how many AI drafts with a date in the window are left out, because no check has passed them
 * @param incompleteLeftOut how many documents are left out because their extraction is incomplete (a duty sentence no
 *                          duty or reason settles yet)
 */
public record Digest(String entityTypeName, LocalDate today, List<DocumentChanges> changes, boolean changesCut,
                     List<DueItem> due, int dueMore, int dueNew, LocalDate textReadOn, String siteUrl, int dueLeftOut,
                     int incompleteLeftOut, List<RetiredItem> retired, int retiredMore) {

    public Digest(String entityTypeName, LocalDate today, List<DocumentChanges> changes, boolean changesCut,
                  List<DueItem> due, int dueMore, int dueNew, LocalDate textReadOn, String siteUrl, int dueLeftOut,
                  int incompleteLeftOut) {
        this(entityTypeName, today, changes, changesCut, due, dueMore, dueNew, textReadOn, siteUrl, dueLeftOut, incompleteLeftOut, List.of(), 0);
    }

    public Digest(String entityTypeName, LocalDate today, List<DocumentChanges> changes, boolean changesCut,
                  List<DueItem> due, int dueMore, int dueNew, LocalDate textReadOn, String siteUrl, int dueLeftOut) {
        this(entityTypeName, today, changes, changesCut, due, dueMore, dueNew, textReadOn, siteUrl, dueLeftOut, 0);
    }

    public Digest(String entityTypeName, LocalDate today, List<DocumentChanges> changes, boolean changesCut,
                  List<DueItem> due, int dueMore, int dueNew, LocalDate textReadOn, String siteUrl) {
        this(entityTypeName, today, changes, changesCut, due, dueMore, dueNew, textReadOn, siteUrl, 0, 0);
    }

    /** The register changes one document caused: duties added, changed (in words a reader sees) and retired. */
    public record DocumentChanges(String documentCode, String documentTitle, String url, int added, int changed, int retired) {}

    /** A duty that no longer applies, and where it went in words ("Carried into ai-md-1-7 (Report frauds within 7 days)."). */
    public record RetiredItem(String title, String documentTitle, String line, String url) {}

    /** A duty with an exact date in the window. {@code source}: its source tag in words. */
    public record DueItem(LocalDate on, String title, String documentTitle, String para, String source, String url) {}

    /** Nothing changed and nothing came into the 30-day window since the last email: no email this week. */
    public boolean nothingNew() {
        return changes.isEmpty() && dueNew == 0;
    }
}
