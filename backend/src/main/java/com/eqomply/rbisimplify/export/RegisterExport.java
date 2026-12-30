package com.eqomply.rbisimplify.export;

import com.eqomply.rbisimplify.common.PublicLinks;
import com.eqomply.rbisimplify.document.DocumentStatusService;
import com.eqomply.rbisimplify.document.Dtos.DocumentSummary;
import com.eqomply.rbisimplify.document.Dtos.ObligationView;
import com.eqomply.rbisimplify.document.Dtos.TakesEffectEvent;
import com.eqomply.rbisimplify.document.Dtos.View;
import com.eqomply.rbisimplify.document.TextReadDates;
import com.eqomply.rbisimplify.document.ViewService;
import com.eqomply.rbisimplify.entitytype.EntityTypeRepository;
import com.eqomply.rbisimplify.obligation.ObligationRepository;
import com.eqomply.rbisimplify.obligation.SourceTag;
import com.eqomply.rbisimplify.obligation.RecentGateState;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The register as a file: CSV for spreadsheets and iCalendar for calendars. Both hold what the Obligations page shows
 * for the same answers and scope, with AI drafts always left out ({@link ExportGate}), say how many lines were left out and why, and say whether the register's checks are met yet (as of the last
 * ten minutes). The calendar never holds AI drafts, and holds high-risk duties only once an editor has checked them.
 */
@Service
public class RegisterExport {
    static final String CALENDAR_NAME = "RBI Simplify dates";

    private final ViewService views;
    private final ObligationRepository obligations;
    private final RecentGateState gate;
    private final TextReadDates readDates;
    private final DocumentStatusService statuses;
    private final PublicLinks links;
    private final Clock clock;
    private final com.eqomply.rbisimplify.document.ChangeFeed feed;
    private final com.eqomply.rbisimplify.successor.SuccessorLines successors;

    public RegisterExport(ViewService views, ObligationRepository obligations, RecentGateState gate, TextReadDates readDates,
                          DocumentStatusService statuses, PublicLinks links, Clock clock, com.eqomply.rbisimplify.document.ChangeFeed feed,
                          com.eqomply.rbisimplify.successor.SuccessorLines successors) {
        this.views = views; this.obligations = obligations; this.gate = gate; this.readDates = readDates;
        this.statuses = statuses; this.links = links; this.clock = clock; this.feed = feed; this.successors = successors;
    }

    /** The most changes one changes export holds. */
    static final int CHANGES_LIMIT = 2000;

    /**
     * The register's changes after {@code since} (a day, read in India time, or an instant), for the same answers and
     * scope as the register CSV, with "Replaced by" for retired duties.
     *
     * @throws IllegalArgumentException for a missing or unreadable {@code since} (a 400)
     */
    @Transactional(readOnly = true)
    public ExportFile changesCsv(Map<String, Object> profile, String scope, String since) {
        ExportScope sc = ExportScope.resolve(scope, profile);
        java.time.Instant after = sinceInstant(since);
        Map<String, Object> answers = sc == ExportScope.MINE ? profile : Map.of();
        if (sc == ExportScope.MINE) {
            View v = views.view(profile);
            if (v.entityTypeName() == null) throw EntityTypeRepository.unknownCode(v.entityType());
        }
        var changes = feed.after(after, CHANGES_LIMIT, answers);
        Set<String> codes = changes.stream().map(com.eqomply.rbisimplify.document.Dtos.SiteChangeView::obligationCode).collect(Collectors.toSet());
        Map<String, SourceTag> tags = new HashMap<>();
        if (!codes.isEmpty()) obligations.findByCodeIn(codes).forEach(o -> tags.put(o.code, SourceTag.of(o)));
        Set<String> retired = changes.stream().filter(c -> "retired".equals(c.kind()))
                .map(com.eqomply.rbisimplify.document.Dtos.SiteChangeView::obligationCode).collect(Collectors.toSet());
        LocalDate today = statuses.today();
        LocalDate from = LocalDate.ofInstant(after, clock.getZone());
        String exportLine = "Exported on " + com.eqomply.rbisimplify.obligation.DueText.date(today) + " "
                + (sc == ExportScope.MINE ? "for your answers" : "for all entity types") + ". AI drafts are left out.";
        return new ExportFile("rbi-simplify-changes-" + today + ".csv", CsvWriter.write(ChangesCsv.rows(changes, tags,
                successors.forCodes(retired), from, readDates.latest(), exportLine, clock.getZone())));
    }

    /** A day ("2026-12-01", from the start of that day in India) or an instant. */
    java.time.Instant sinceInstant(String since) {
        if (since == null || since.isBlank()) throw new IllegalArgumentException("since is required: a day such as 2026-12-01.");
        String s = since.strip();
        try {
            return LocalDate.parse(s).atStartOfDay(clock.getZone()).toInstant();
        } catch (java.time.format.DateTimeParseException e) {
            try {
                return java.time.Instant.parse(s);
            } catch (java.time.format.DateTimeParseException e2) {
                throw new IllegalArgumentException("since must be a day such as 2026-12-01, or an instant.");
            }
        }
    }

    /** A file to download: its name and its text. */
    public record ExportFile(String filename, String body) {}

    /** The CSV. AI drafts never leave the app, so {@code includeUncheckedAi} is ignored (kept for older callers). */
    @Transactional(readOnly = true)
    public ExportFile csv(Map<String, Object> profile, String scope, boolean includeUncheckedAi) {
        RegisterSnapshot s = snapshot(profile, ExportScope.resolve(scope, profile), false);
        return new ExportFile("rbi-simplify-register-" + s.today() + ".csv", CsvWriter.write(RegisterCsv.rows(s, clock.getZone())));
    }

    /** The calendar. AI drafts never reach it either, so {@code includeUncheckedAi} is ignored. */
    @Transactional(readOnly = true)
    public ExportFile ics(Map<String, Object> profile, String scope, boolean includeUncheckedAi) {
        RegisterSnapshot s = snapshot(profile, ExportScope.resolve(scope, profile), false);
        RegisterCalendar.Built cal = RegisterCalendar.build(s, links, clock.getZone());
        // Duties that stopped applying: their events go out cancelled, so a calendar that imported them drops them.
        List<ObligationView> gone = views.view(ExportScope.resolve(scope, profile) == ExportScope.MINE ? profile : Map.of(), true)
                .obligations().stream().filter(o -> !o.live() && o.successor() != null).toList();
        List<IcsWriter.CalendarEvent> events = new ArrayList<>(cal.events());
        Set<String> uids = events.stream().map(IcsWriter.CalendarEvent::uid).collect(Collectors.toSet());
        for (IcsWriter.CalendarEvent c : RegisterCalendar.cancelled(gone, s.today(), links, clock.getZone(), s.textReadOn()))
            if (uids.add(c.uid())) events.add(c);
        return new ExportFile("rbi-simplify-dates-" + s.today() + ".ics",
                IcsWriter.write(CALENDAR_NAME, cal.leftOutLine(), clock.instant(), events));
    }

    RegisterSnapshot snapshot(Map<String, Object> profile, ExportScope scope, boolean includeUncheckedAi) {
        View view = views.view(scope == ExportScope.MINE ? profile : Map.of());
        if (scope == ExportScope.MINE && view.entityTypeName() == null)
            throw EntityTypeRepository.unknownCode(view.entityType());
        List<ObligationView> rows = view.obligations().stream()
                .filter(o -> ExportGate.inRegisterFile(o.sourceTag().kind())).toList();
        Map<String, DocumentSummary> docs = view.documents().stream()
                .collect(Collectors.toMap(DocumentSummary::code, Function.identity(), (a, b) -> a));
        LocalDate today = statuses.today();
        EventTags tags = eventTags(view.events());
        return new RegisterSnapshot(rows, docs, view.events(), tags.allowed(),
                scope == ExportScope.MINE ? view.entityTypeName() : null, includeUncheckedAi, today, readDates.latest(), gate.get(),
                view.obligations(), tags.leftOutAi(), tags.leftOutHighRisk());
    }

    private record EventTags(Map<String, SourceTag> allowed, int leftOutAi, int leftOutHighRisk) {}

    /** The source tag of each "takes effect" duty among the events that may reach the calendar, and how many may not. */
    private EventTags eventTags(List<TakesEffectEvent> events) {
        Set<String> codes = events.stream().map(TakesEffectEvent::obligationCode).filter(Objects::nonNull).collect(Collectors.toSet());
        if (codes.isEmpty()) return new EventTags(Map.of(), 0, 0);
        Map<String, SourceTag> out = new HashMap<>();
        int[] left = new int[2];
        obligations.findByCodeIn(codes).forEach(o -> {
            SourceTag tag = SourceTag.of(o);
            String type = o.dutyType == null ? null : o.dutyType.dbValue();
            if (ExportGate.inCalendar(tag.kind().name(), type, o.penalisedTheme)) out.put(o.code, tag);
            else left[ExportGate.aiDraft(tag.kind().name()) ? 0 : 1]++;
        });
        return new EventTags(out, left[0], left[1]);
    }
}
