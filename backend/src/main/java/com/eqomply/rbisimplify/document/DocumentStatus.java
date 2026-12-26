package com.eqomply.rbisimplify.document;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Where a document stands today, computed from its dates. See {@link DocumentStatusCalculator}. */
public enum DocumentStatus {
    ISSUED("Issued", true),
    IN_FORCE_FROM("In force from", true),
    IN_FORCE("In force", true),
    PARTLY_IN_FORCE("Partly in force", true),
    AMENDED("Amended", true),
    SUPERSEDED("Superseded", false),
    REPEALED("Repealed", false),
    WITHDRAWN("Withdrawn", false),
    DRAFT("Draft", false);

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final String label;
    private final boolean live;

    DocumentStatus(String label, boolean live) { this.label = label; this.live = live; }

    /** Whether its obligations count in the register. */
    public boolean live() { return live; }

    /** The words shown to readers. Some carry a date: "In force from 1 Jan 2027", "In force, amended 24 Jun 2026". */
    public String label(LocalDate date) {
        if (date == null) return label;
        return switch (this) {
            case IN_FORCE_FROM -> "In force from " + DAY.format(date);
            case AMENDED -> "In force, amended " + DAY.format(date);
            default -> label;
        };
    }

    public static DocumentStatus of(EndKind kind) {
        return switch (kind) {
            case WITHDRAWN -> WITHDRAWN;
            case SUPERSEDED -> SUPERSEDED;
            case REPEALED -> REPEALED;
        };
    }
}
