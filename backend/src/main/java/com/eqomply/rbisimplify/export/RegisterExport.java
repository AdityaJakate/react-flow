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
 * for the same answers and scope, with unchecked AI duties left out unless asked for, and say whether the register's
 * checks are met yet (as of the last ten minutes).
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

    public RegisterExport(ViewService views, ObligationRepository obligations, RecentGateState gate, TextReadDates readDates,
                          DocumentStatusService statuses, PublicLinks links, Clock clock) {
        this.views = views; this.obligations = obligations; this.gate = gate; this.readDates = readDates;
        this.statuses = statuses; this.links = links; this.clock = clock;
    }

    /** A file to download: its name and its text. */
    public record ExportFile(String filename, String body) {}

    @Transactional(readOnly = true)
    public ExportFile csv(Map<String, Object> profile, String scope, boolean includeUncheckedAi) {
        RegisterSnapshot s = snapshot(profile, ExportScope.resolve(scope, profile), includeUncheckedAi);
        return new ExportFile("rbi-simplify-register-" + s.today() + ".csv", CsvWriter.write(RegisterCsv.rows(s, clock.getZone())));
    }

    @Transactional(readOnly = true)
    public ExportFile ics(Map<String, Object> profile, String scope, boolean includeUncheckedAi) {
        RegisterSnapshot s = snapshot(profile, ExportScope.resolve(scope, profile), includeUncheckedAi);
        return new ExportFile("rbi-simplify-dates-" + s.today() + ".ics",
                IcsWriter.write(CALENDAR_NAME, clock.instant(), RegisterCalendar.events(s, links, clock.getZone())));
    }

    RegisterSnapshot snapshot(Map<String, Object> profile, ExportScope scope, boolean includeUncheckedAi) {
        View view = views.view(scope == ExportScope.MINE ? profile : Map.of());
        if (scope == ExportScope.MINE && view.entityTypeName() == null)
            throw EntityTypeRepository.unknownCode(view.entityType());
        List<ObligationView> rows = view.obligations().stream()
                .filter(o -> includeUncheckedAi || !aiUnchecked(o.sourceTag().kind())).toList();
        Map<String, DocumentSummary> docs = view.documents().stream()
                .collect(Collectors.toMap(DocumentSummary::code, Function.identity(), (a, b) -> a));
        LocalDate today = statuses.today();
        return new RegisterSnapshot(rows, docs, view.events(), eventTags(view.events(), includeUncheckedAi),
                scope == ExportScope.MINE ? view.entityTypeName() : null, includeUncheckedAi, today, readDates.latest(), gate.get());
    }

    /** The source tag of each "takes effect" duty among the events, without the unchecked AI ones unless asked for. */
    private Map<String, SourceTag> eventTags(List<TakesEffectEvent> events, boolean includeUncheckedAi) {
        Set<String> codes = events.stream().map(TakesEffectEvent::obligationCode).filter(Objects::nonNull).collect(Collectors.toSet());
        if (codes.isEmpty()) return Map.of();
        Map<String, SourceTag> out = new HashMap<>();
        obligations.findByCodeIn(codes).forEach(o -> {
            SourceTag tag = SourceTag.of(o);
            if (includeUncheckedAi || tag.kind() != SourceTag.Kind.AI_UNCHECKED) out.put(o.code, tag);
        });
        return out;
    }

    private static boolean aiUnchecked(String kind) {
        return SourceTag.Kind.AI_UNCHECKED.name().equals(kind);
    }
}
