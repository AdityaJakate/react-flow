package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * The versions of one paragraph over time, and what to write when its text changes from a day on. A version is valid
 * from {@code validFrom} (inclusive) to {@code validTo} (exclusive, open when null); one that ends the day it starts was
 * replaced that day and is never valid. Changing the text never edits a version's words: it closes the version that
 * covers the day and opens a new one, so every text RBI ever had stays. Pure.
 */
public final class VersionTimeline {
    private VersionTimeline() {}

    /** One stored version. {@code id} null for one not written yet. */
    public record Version(Long id, String body, LocalDate validFrom, LocalDate validTo, String madeBy, String closedBy) {
        public Version {
            Objects.requireNonNull(validFrom, "validFrom");
            if (validTo != null && validTo.isBefore(validFrom)) throw new IllegalArgumentException("A version ends after it starts.");
        }

        /** In force on {@code day}. */
        public boolean validOn(LocalDate day) {
            return !validFrom.isAfter(day) && (validTo == null || day.isBefore(validTo));
        }

        /** Replaced the day it started, so never in force. */
        public boolean empty() { return validTo != null && validTo.equals(validFrom); }
    }

    /**
     * What a change writes. {@code close}: the version to end on {@code closeOn} (null when none covers the day);
     * {@code open}: the new version (null for a delete); {@code unchanged}: the text already reads so, nothing to write;
     * {@code refused}: why it can't be written (nothing is written then).
     */
    public record Plan(Version close, LocalDate closeOn, String closedBy, Version open, boolean unchanged, String refused) {
        public boolean writes() { return refused == null && !unchanged && (close != null || open != null); }

        static Plan refuse(String why) { return new Plan(null, null, null, null, false, why); }

        static Plan nothing() { return new Plan(null, null, null, null, true, null); }
    }

    /** The version in force on {@code day}, or null. */
    public static Version on(List<Version> versions, LocalDate day) {
        for (Version v : versions) if (v.validOn(day)) return v;
        return null;
    }

    /** The versions in start order, those never in force left out. */
    public static List<Version> inForce(List<Version> versions) {
        List<Version> out = new ArrayList<>();
        for (Version v : versions) if (!v.empty()) out.add(v);
        out.sort(Comparator.comparing(Version::validFrom));
        return out;
    }

    /** The first version in force after {@code day}'s version ends, or the first one starting after {@code day}; null when none. */
    public static Version nextAfter(List<Version> versions, LocalDate day) {
        Version current = on(versions, day);
        LocalDate after = current == null ? day : current.validTo();
        if (after == null) return null;
        for (Version v : inForce(versions)) {
            if (current == null ? v.validFrom().isAfter(day) : !v.validFrom().isBefore(after)) return v;
        }
        return null;
    }

    /** The earliest day of any version in force, or null when there is none. */
    public static LocalDate firstDay(List<Version> versions) {
        List<Version> f = inForce(versions);
        return f.isEmpty() ? null : f.get(0).validFrom();
    }

    /**
     * What to write so that from {@code from} the paragraph reads {@code body} ({@code body} null: it is deleted from
     * then). The version covering {@code from} is closed on that day and the new one runs until the old one would have
     * ended, so a later version stays where it is.
     */
    public static Plan change(List<Version> versions, LocalDate from, String body, String madeBy) {
        Objects.requireNonNull(from, "from");
        Version covering = on(versions, from);
        if (covering == null) {
            if (body == null) return Plan.refuse("The paragraph is not in force on " + from + ".");
            Version next = null;
            for (Version v : inForce(versions)) if (v.validFrom().isAfter(from)) { next = v; break; }
            return new Plan(null, null, null, new Version(null, body, from, next == null ? null : next.validFrom(), madeBy, null), false, null);
        }
        if (body != null && sameText(covering.body(), body)) return Plan.nothing();
        Version open = body == null ? null : new Version(null, body, from, covering.validTo(), madeBy, null);
        return new Plan(covering, from, madeBy, open, false, null);
    }

    /** The same words, ignoring only differences of spacing (RBI's pages differ in spaces between readings). */
    public static boolean sameText(String a, String b) {
        return Objects.equals(squash(a), squash(b));
    }

    static String squash(String s) {
        return s == null ? null : s.replace('\u00a0', ' ').replaceAll("\\s+", " ").strip();
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(44)
    public static final class Description extends PartDescription {
        public Description() {
            super("paragraph-versions", "Paragraph versions and the text as on a day",
                    "Read RBI's pages (rbi-import, reread-rbi-text), apply amendments (apply-amendments), and a document's page with an as-on date.",
                    List.of(
                            "Every stored text of a paragraph is a version, valid from a day up to the day the next one starts; the stored paragraph is the version valid today.",
                            "A change never edits a version's words: it ends the version that covers the day and starts a new one, so every text RBI had stays.",
                            "Paragraphs stored before versions existed were given one version each, valid from their document's issue date.",
                            "A new reading of RBI's page versions only paragraphs whose words differ, ignoring spacing; the new version starts on RBI's \"updated as on\" date when that is later, else today.",
                            "A paragraph RBI's page no longer shows is kept; one an amendment changed that the page still shows as before is left as the amendment made it.",
                            "The text as on a day is each paragraph's version valid that day, marked with the first change after it: changed, or deleted, and by whom."),
                    List.of(
                            "Text stored before versions existed is taken as valid from the document's issue date, though it may already hold later changes.",
                            "The preamble has no versions.",
                            "Paragraphs are told apart by chapter and number, so RBI renumbering a paragraph reads as one deleted and one added."));
        }
    }
}
