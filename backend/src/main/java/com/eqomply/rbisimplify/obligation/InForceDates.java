package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.common.RbiDates;
import com.eqomply.rbisimplify.document.Chapter;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.Paragraph;
import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A duty's three dates: when its document was issued, when the duty is in force from, and when it is first due. Read
 * by rules only, never by AI. Pure.
 *
 * <p>In force from, first found of: the duty's own words ("with effect from April 1, 2027", "w.e.f.", "effective
 * from", "on and from", in its exact sentence or due wording); the cited paragraph's own start date; the start date
 * the due rules read ("from April 1, 2027"); the document's commencement sentence ("shall come into force on ...", or
 * "with immediate effect", which is the issue date); the document's effective date; its issue date. First due: a
 * fixed due date, or a recurring duty's first exact date on or after the in-force date ({@link DueSchedule}); else none.
 */
public final class InForceDates {
    private InForceDates() {}

    /** The three dates as stored on an obligation. */
    public record Dates(LocalDate issuedOn, LocalDate inForceFrom, LocalDate firstDueOn) {}

    /** What a document gives every duty of it: its dates, its commencement date and each paragraph's own start date. */
    public record DocumentDates(LocalDate issuedOn, LocalDate effectiveOn, LocalDate commencesOn, Map<String, LocalDate> paragraphStarts) {
        public static final DocumentDates NONE = new DocumentDates(null, null, null, Map.of());
    }

    static final Pattern OWN_START = Pattern.compile("\\b(with effect from|w\\.\\s?e\\.\\s?f\\.?|effective from|on and from|on and after"
            + "|shall come into (?:force|effect) (?:on|from)|shall be effective (?:on|from)|come into (?:force|effect) (?:on|from))\\s+",
            Pattern.CASE_INSENSITIVE);
    static final Pattern COMMENCEMENT = Pattern.compile("\\b(come into force|come into effect|comes into force|comes into effect"
            + "|effective from|with immediate effect|take effect|takes effect|shall be effective)\\b", Pattern.CASE_INSENSITIVE);
    static final Pattern IMMEDIATE = Pattern.compile("\\b(with immediate effect|immediately|from the date of (?:its |their )?(?:issue|issuance)"
            + "|from the date of this (?:circular|notification|direction)|upon issuance|on the date of (?:its )?issue)\\b", Pattern.CASE_INSENSITIVE);
    /** Words that say the start is not a fixed day, so no date is read from the sentence. */
    private static final Pattern UNFIXED = Pattern.compile("\\b(as may be notified|on such date|to be notified)\\b", Pattern.CASE_INSENSITIVE);

    /** The document's dates, its commencement date read from its own text, and the start dates its paragraphs carry. */
    public static DocumentDates of(Document d) {
        Map<String, LocalDate> starts = new HashMap<>();
        List<String> texts = new ArrayList<>();
        if (d.preamble != null) texts.add(d.preamble);
        for (Chapter c : d.chapters) {
            for (Paragraph p : c.paragraphs) {
                if (p.effectiveFrom != null) starts.putIfAbsent(ParagraphIndex.key(p.no), p.effectiveFrom);
                if (p.body != null) texts.add(p.body);
            }
        }
        return new DocumentDates(d.issuedOn, d.effectiveOn, commencement(texts, d.issuedOn), Map.copyOf(starts));
    }

    /**
     * The date the document's first commencement sentence gives: its first date, or the issue date for "with
     * immediate effect" and the like; null when no text says when it starts.
     */
    public static LocalDate commencement(List<String> texts, LocalDate issuedOn) {
        for (String t : texts) {
            for (String sentence : sentences(t)) {
                if (!COMMENCEMENT.matcher(sentence).find() || UNFIXED.matcher(sentence).find()) continue;
                Optional<LocalDate> on = RbiDates.firstDate(sentence);
                if (on.isPresent()) return on.get();
                if (IMMEDIATE.matcher(sentence).find()) return issuedOn;
            }
        }
        return null;
    }

    /** The date the duty's own words start it from, or null. */
    public static LocalDate ownStart(String... texts) {
        for (String t : texts) {
            if (t == null) continue;
            Matcher m = OWN_START.matcher(t);
            while (m.find()) {
                Optional<RbiDates.Found> f = RbiDates.find(t.substring(m.end()));
                if (f.isPresent() && f.get().start() <= 3) return f.get().date();
            }
        }
        return null;
    }

    /** The duty's three dates. */
    public static Dates of(Obligation o, DocumentDates doc) {
        LocalDate inForce = inForceFrom(o, doc);
        return new Dates(doc.issuedOn(), inForce, firstDueOn(o.dueRule(), inForce));
    }

    /** Writes the three dates onto the obligation; true when one of them changed. */
    public static boolean apply(Obligation o, DocumentDates doc) {
        Dates d = of(o, doc);
        boolean changed = !Objects.equals(o.issuedOn, d.issuedOn()) || !Objects.equals(o.inForceFrom, d.inForceFrom())
                || !Objects.equals(o.firstDueOn, d.firstDueOn());
        o.issuedOn = d.issuedOn(); o.inForceFrom = d.inForceFrom(); o.firstDueOn = d.firstDueOn();
        return changed;
    }

    static LocalDate inForceFrom(Obligation o, DocumentDates doc) {
        LocalDate own = ownStart(o.quoteSentence(), o.dueText);
        if (own != null) return own;
        String first = DueRuleParser.firstPara(o.para);
        LocalDate para = first == null ? null : doc.paragraphStarts().get(ParagraphIndex.key(first));
        if (para == null && first != null) para = doc.paragraphStarts().get(ParagraphIndex.key(first.replaceFirst("\\(.*$", "")));
        if (para != null) return para;
        if (o.effectiveFrom != null) return o.effectiveFrom;
        if (doc.commencesOn() != null) return doc.commencesOn();
        if (doc.effectiveOn() != null) return doc.effectiveOn();
        return doc.issuedOn();
    }

    /** A fixed due date, or a recurring duty's first exact date on or after {@code inForceFrom}; else null. */
    public static LocalDate firstDueOn(DueRule r, LocalDate inForceFrom) {
        if (r == null) return null;
        if (r.kind() == DueKind.FIXED) return r.dueOn();
        if (r.kind() != DueKind.RECURRING || inForceFrom == null) return null;
        LocalDate start = r.effectiveFrom() != null && r.effectiveFrom().isAfter(inForceFrom) ? r.effectiveFrom() : inForceFrom;
        return DueSchedule.of(r).map(s -> s.next(start)).orElse(null);
    }

    private static List<String> sentences(String body) {
        List<String> out = new ArrayList<>();
        for (QuoteSpan s : SentencePicker.units(body)) out.add(s.in(body));
        return out;
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(42)
    public static final class Description extends PartDescription {
        public Description() {
            super("in-force-dates", "Three dates per duty",
                    "Simplify with AI and editors' changes when they store a duty, and the job that backfills duty dates and bearers.",
                    List.of(
                            "Issued: the document's issue date.",
                            "In force from, the first found of: the duty's own words (\"with effect from April 1, 2027\", \"w.e.f.\", \"effective from\", \"on and from\") in its exact sentence or due wording; the cited paragraph's own start date; the start date the due rules read; the document's commencement sentence; the document's effective date; its issue date.",
                            "The commencement sentence is the first sentence of the document's text that says \"come into force\", \"come into effect\", \"effective from\", \"take effect\" or \"with immediate effect\". Its first date is used; \"with immediate effect\" or \"from the date of issue\" with no date is the issue date.",
                            "First due: a fixed due date, or for a recurring duty its first exact date on or after the in-force date. A duty due within some days of an event has no first due date.",
                            "The calendar puts a duty on its first due date while that is still ahead, and readers see \"Starts <date>\" while the in-force date is ahead."),
                    List.of(
                            "Only dates written like \"April 1, 2027\", \"1 April 2027\" or \"2027-04-01\" are read. \"From the next financial year\" gives no date.",
                            "\"As may be notified\" gives no commencement date, so the document's effective or issue date is used.",
                            "A recurring duty whose wording names no exact day (\"within 15 days of each quarter end\") has no first due date.",
                            "Rules only: the AI's reading never sets these dates."));
        }
    }
}
