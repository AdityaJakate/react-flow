package com.eqomply.rbisimplify.export;

import com.eqomply.rbisimplify.common.IndependenceLine;
import com.eqomply.rbisimplify.common.PublicLinks;
import com.eqomply.rbisimplify.document.DtoMapper;
import com.eqomply.rbisimplify.document.Dtos.DocumentSummary;
import com.eqomply.rbisimplify.document.Dtos.ObligationView;
import com.eqomply.rbisimplify.document.Dtos.TakesEffectEvent;
import com.eqomply.rbisimplify.export.IcsWriter.CalendarEvent;
import com.eqomply.rbisimplify.obligation.DueKind;
import com.eqomply.rbisimplify.obligation.DueRule;
import com.eqomply.rbisimplify.obligation.SourceTag;
import com.eqomply.rbisimplify.obligation.SourceTagText;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The register's dates as calendar events, today and later: fixed due dates, the first due date of a duty that is in
 * force from a later day, duties that only say when rules take effect, and documents in force from a future date. Each UID is built from the code, the kind and the date, so a
 * calendar that imports the file again updates events instead of doubling them. AI drafts never reach it, and a
 * high-risk duty only once an editor has checked it ({@link ExportGate#inCalendar}). Pure.
 */
public final class RegisterCalendar {
    private RegisterCalendar() {}

    static final String DOMAIN = "@rbi-simplify";
    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;

    /** The events, and how many dated lines were left out as AI drafts and as high-risk lines no editor has checked. */
    public record Built(List<CalendarEvent> events, int leftOutAiDrafts, int leftOutHighRisk) {
        /** The calendar's header line on what was left out and why. */
        public String leftOutLine() {
            return ExportGate.leftOutLine(leftOutAiDrafts, leftOutHighRisk);
        }
    }

    public static List<CalendarEvent> events(RegisterSnapshot s, PublicLinks links, ZoneId zone) {
        return build(s, links, zone).events();
    }

    public static Built build(RegisterSnapshot s, PublicLinks links, ZoneId zone) {
        List<CalendarEvent> out = new ArrayList<>();
        int ai = s.eventsLeftOutAi(), risky = s.eventsLeftOutHighRisk();
        for (ObligationView o : s.allObligations()) {
            DueRule r = DtoMapper.dueRuleOf(o);
            LocalDate on = calendarDate(r, o.firstDueOn(), s.today());
            if (on == null) continue;
            if (!ExportGate.inCalendar(o.sourceTag().kind(), o.dutyType(), o.penalisedTheme())) {
                if (ExportGate.aiDraft(o.sourceTag().kind())) ai++; else risky++;
                continue;
            }
            boolean first = r.kind() != DueKind.FIXED;
            out.add(new CalendarEvent(uid(o.code(), first ? "first-due" : "due", on), on, (first ? "First due: " : "Due: ") + o.title(),
                    description(o.plain(), o.para(), o.documentTitle(), SourceTagText.of(DtoMapper.tag(o.sourceTag()), zone), s),
                    url(s.document(o.documentCode()), o.documentCode(), links)));
        }
        for (TakesEffectEvent e : s.events()) {
            if (e.on() == null || e.on().isBefore(s.today())) continue;
            DocumentSummary doc = s.document(e.documentCode());
            if (e.obligationCode() != null) {
                SourceTag tag = s.eventTags().get(e.obligationCode());
                if (tag == null) continue; // left out with unchecked AI, or no longer stored
                out.add(new CalendarEvent(uid(e.obligationCode(), "takes-effect", e.on()), e.on(), "Takes effect: " + e.title(),
                        description(null, null, e.documentTitle(), SourceTagText.of(tag, zone), s), url(doc, e.documentCode(), links)));
            } else {
                out.add(new CalendarEvent(uid(e.documentCode(), "effective", e.on()), e.on(), "In force: " + e.documentTitle(),
                        description(null, null, e.documentTitle(), null, s), url(doc, e.documentCode(), links)));
            }
        }
        out.sort(Comparator.comparing(CalendarEvent::on).thenComparing(CalendarEvent::uid));
        return new Built(out, ai, risky);
    }

    /**
     * Duties that stopped applying whose calendar day is still ahead and that the calendar would have held: each as a
     * cancelled event with the same UID as before, its description starting with where the duty went.
     */
    public static List<CalendarEvent> cancelled(List<ObligationView> retired, LocalDate today, PublicLinks links, ZoneId zone,
                                                LocalDate textReadOn) {
        List<CalendarEvent> out = new ArrayList<>();
        for (ObligationView o : retired) {
            if (o.successor() == null) continue;
            DueRule r = DtoMapper.dueRuleOf(o);
            LocalDate on = calendarDate(r, o.firstDueOn(), today);
            if (on == null || !ExportGate.inCalendar(o.sourceTag().kind(), o.dutyType(), o.penalisedTheme())) continue;
            boolean first = r.kind() != DueKind.FIXED;
            List<String> lines = new ArrayList<>();
            lines.add(com.eqomply.rbisimplify.successor.SuccessorLines.sentence(o.successor()));
            lines.add("This duty no longer applies.");
            if (o.documentTitle() != null) lines.add("Document: " + o.documentTitle() + ".");
            lines.add(IndependenceLine.text(textReadOn));
            out.add(new CalendarEvent(uid(o.code(), first ? "first-due" : "due", on), on, "Cancelled: " + (first ? "First due: " : "Due: ") + o.title(),
                    String.join("\n", lines), links.document(o.documentCode()), null, CalendarEvent.CANCELLED));
        }
        out.sort(Comparator.comparing(CalendarEvent::on).thenComparing(CalendarEvent::uid));
        return out;
    }

    /**
     * The day a duty goes in the calendar: a fixed due date, else its first due date ({@link
     * com.eqomply.rbisimplify.obligation.InForceDates}) for a duty that starts later; null when that day has passed or
     * there is none. A recurring duty already in force is in the returns calendar, not here.
     */
    static LocalDate calendarDate(DueRule r, LocalDate firstDueOn, LocalDate today) {
        LocalDate on = r.kind() == DueKind.FIXED ? r.dueOn() : firstDueOn;
        return on == null || on.isBefore(today) ? null : on;
    }

    /** "ai-md-1-12-due-20270331@rbi-simplify": only letters, digits, dot, underscore and hyphen before the domain. */
    static String uid(String code, String kind, LocalDate on) {
        return code.replaceAll("[^A-Za-z0-9._-]", "-") + "-" + kind + "-" + DAY.format(on) + DOMAIN;
    }

    private static String description(String plain, String para, String documentTitle, String source, RegisterSnapshot s) {
        List<String> lines = new ArrayList<>();
        if (plain != null && !plain.isBlank()) lines.add(plain);
        if (para != null && !para.isBlank()) lines.add("Para " + para + ".");
        if (documentTitle != null) lines.add("Document: " + documentTitle + ".");
        if (source != null) lines.add("Source: " + source + ".");
        lines.add(IndependenceLine.text(s.textReadOn()));
        return String.join("\n", lines);
    }

    /** The document's page here, else RBI's own page. */
    private static String url(DocumentSummary doc, String code, PublicLinks links) {
        String here = links.document(code);
        return here != null ? here : doc == null ? null : doc.sourceUrl();
    }
}
