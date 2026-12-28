package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * A reader's contact as editors see it before they reveal it: an email as its first letter, "***" and its domain
 * ("a***@gmail.com"); a phone number as stars and its last four digits ("******3210"); anything else as its first
 * character and "***". Pure.
 */
public final class ContactMask {
    private ContactMask() {}

    public static final int KEEP_DAYS = 90;

    public static String mask(String contact) {
        if (contact == null || contact.isBlank()) return null;
        String c = contact.strip();
        int at = c.indexOf('@');
        if (at > 0 && at < c.length() - 1) return c.charAt(0) + "***" + c.substring(at);
        String digits = c.replaceAll("[^0-9]", "");
        if (digits.length() >= 7 && c.matches("[0-9+()\\s.-]+")) return "*".repeat(digits.length() - 4) + digits.substring(digits.length() - 4);
        return c.charAt(0) + "***";
    }

    /** What the admin's How it works page says about readers' contacts. Keep it true when the rules above change. */
    @Component
    @Order(90)
    public static final class Description extends PartDescription {
        public Description() {
            super("report-contacts", "Readers' contacts on reports",
                    "Looks wrong reports from readers, and Admin, Reports.",
                    List.of(
                            "A reader may leave an email or phone number with a report, only so an editor can reply about it.",
                            "The contact is kept apart from the report and shown to editors masked: a***@gmail.com, ******3210.",
                            "An editor can reveal it to reply; every reveal is written to the admin log.",
                            "When a report is marked fixed or checked with no change, its contact is deleted 90 days later by a daily job; reopening the report stops that.",
                            "Readers follow their report with a private link that shows its type, status and the editor's note, never the message or contact."),
                    List.of(
                            "A contact typed into the message itself is not masked or deleted by these rules.",
                            "Reports sent before tracking existed have no tracking link."));
        }
    }
}
