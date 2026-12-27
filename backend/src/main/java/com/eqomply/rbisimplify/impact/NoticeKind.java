package com.eqomply.rbisimplify.impact;

/** How a document changes a paragraph, as a paragraph's change notice says it. */
public enum NoticeKind {
    CHANGED("Changed"), INSERTED("Inserted"), DELETED("Deleted"), REPEALED("Repealed");

    private final String label;

    NoticeKind(String label) { this.label = label; }

    public String label() { return label; }

    /** A comparison row's kind as a notice: Added is Inserted, Removed is Deleted; "Same" changes nothing (null). */
    public static NoticeKind ofRow(String rowKind) {
        if (rowKind == null) return CHANGED;
        return switch (rowKind.strip()) {
            case "Same" -> null;
            case "Added" -> INSERTED;
            case "Removed" -> DELETED;
            default -> CHANGED;
        };
    }

    /** A document that names the paragraph without a comparison row: it changes it, or repeals it with the whole. */
    public static NoticeKind ofRelation(String relation) {
        return AmendmentReader.REPEALS.equals(relation) ? REPEALED : CHANGED;
    }
}
