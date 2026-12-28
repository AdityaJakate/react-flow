package com.eqomply.rbisimplify.impact;

import com.eqomply.rbisimplify.document.*;
import com.eqomply.rbisimplify.document.DocumentStatusService.Statuses;
import com.eqomply.rbisimplify.document.Dtos.*;
import com.eqomply.rbisimplify.impact.AmendmentReader.Target;
import com.eqomply.rbisimplify.impact.ImpactNote.*;
import com.eqomply.rbisimplify.match.DocumentMatch;
import com.eqomply.rbisimplify.match.MatchService;
import com.eqomply.rbisimplify.match.ProfileMatch;
import com.eqomply.rbisimplify.obligation.*;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Stream;

/** Builds the {@link ImpactNote} of one published document for one reader's answers. */
@Service
@Transactional(readOnly = true)
public class ImpactNoteService {
    static final String NOTHING_TO_COMPARE = "No earlier text stored to compare";
    static final String SAME = "Same";
    private static final SourceTagView OUR_READING = new SourceTagView(SourceTag.Kind.OUR_MAPPING.name(), null, null);

    private final ViewService views;
    private final MatchService matches;
    private final DocumentStatusService statuses;
    private final AmendmentReader amendments;
    private final ObligationChangeRepository changes;
    private final TextReadDates textReadDates;

    public ImpactNoteService(ViewService views, MatchService matches, DocumentStatusService statuses, AmendmentReader amendments,
                             ObligationChangeRepository changes, TextReadDates textReadDates) {
        this.views = views; this.matches = matches; this.statuses = statuses; this.amendments = amendments;
        this.changes = changes; this.textReadDates = textReadDates;
    }

    public ImpactNote note(String code, Map<String, Object> profile) {
        Document d = views.published(code);
        Statuses status = statuses.all();
        List<Obligation> current = views.currentObligations(d);
        ProfileMatch reader = matches.forProfile(profile).orElse(null);
        DocumentMatch match = reader == null ? null : reader.match(d, ViewService.rules(current));

        List<Target> targets = amendments.targets(d);
        List<ComparedText> compared = amendments.compare(d, targets, AmendmentReader.wordsOf(d, current));
        List<ObligationChange> log = changes.findByDocumentNewestFirst(d);
        ObligationChanges changed = obligationChanges(log, status, reader);
        List<Obligation> scanned = union(current, changedObligations(log));
        ImpactSignal board = signal(scanned, status, o -> DutyPhrases.boardApproval(texts(o)));
        ImpactSignal reporting = signal(scanned, status, o -> DutyPhrases.reportingToRbi(texts(o)));
        Optional<RbiDepartments.Department> dept = RbiDepartments.fromRefNo(d.refNo);

        return new ImpactNote(DtoMapper.summary(d, status.of(d), reader, match),
                dept.map(RbiDepartments.Department::name).orElse(null), dept.map(RbiDepartments.Department::code).orElse(null),
                targets.stream().map(t -> amended(t, status, compared)).toList(),
                effectiveDates(d, current),
                match == null ? null : appliesWord(match),
                reader == null ? List.of() : reader.reasons(match),
                reader == null ? List.of() : reader.answersUsed(rulesRead(d, reader, current)),
                new TextChanges(compared, compared.isEmpty() ? NOTHING_TO_COMPARE : null),
                changed, board, reporting,
                aiParts(d, changed, board, reporting),
                d.summary == null ? List.of() : d.summary, d.summaryKind, d.aiChanges,
                statuses.today(), textReadDates.of(d), ImpactNote.DISCLAIMER);
    }

    private static String appliesWord(DocumentMatch m) {
        return switch (m.kind()) {
            case APPLIES -> "yes";
            case PARTLY -> "partly";
            case NOT_MATCHED -> "no";
        };
    }

    private static List<JsonNode> rulesRead(Document d, ProfileMatch reader, List<Obligation> current) {
        List<JsonNode> rules = new ArrayList<>();
        if (d.applicability != null) rules.add(d.applicability);
        rules.addAll(reader.chapterRules(d));
        rules.addAll(ViewService.rules(current));
        return rules;
    }

    private static AmendedDocument amended(Target t, Statuses status, List<ComparedText> compared) {
        Document a = t.document();
        ComputedStatus s = status.of(a);
        List<String> paras = compared.stream().filter(c -> c.document().code().equals(a.code))
                .flatMap(c -> c.rows().stream()).filter(r -> r.attributed() && !SAME.equalsIgnoreCase(r.kind()))
                .map(TextChangeRow::para).distinct().toList();
        return new AmendedDocument(DtoMapper.ref(a), a.docType, s.label(), s.kind().name(), t.relation(), paras);
    }

    private static EffectiveDates effectiveDates(Document d, List<Obligation> current) {
        List<ParagraphDate> paras = d.chapters.stream().flatMap(c -> c.paragraphs.stream())
                .filter(p -> p.effectiveFrom != null && !p.effectiveFrom.equals(d.effectiveOn))
                .map(p -> new ParagraphDate(p.no, p.effectiveFrom)).toList();
        List<TakesEffectEvent> takesEffect = current.stream().filter(o -> o.dueKind == DueKind.TAKES_EFFECT)
                .map(o -> new TakesEffectEvent(d.code, DtoMapper.shortTitle(d), o.code, o.title,
                        o.effectiveFrom != null ? o.effectiveFrom : d.effectiveOn)).toList();
        return new EffectiveDates(d.effectiveText, d.effectiveOn, d.endedOn, paras, takesEffect);
    }

    /** The register changes this document caused (its change log, newest first): newest entry per obligation and kind, in register order. */
    private static ObligationChanges obligationChanges(List<ObligationChange> log, Statuses status, ProfileMatch reader) {
        Map<ObligationChange.Kind, Map<Long, ObligationChange>> byKind = new EnumMap<>(ObligationChange.Kind.class);
        for (ObligationChange c : log)
            byKind.computeIfAbsent(c.kind, k -> new LinkedHashMap<>()).putIfAbsent(c.obligation.id, c);
        Function<ObligationChange.Kind, List<ImpactObligation>> list = kind -> byKind.getOrDefault(kind, Map.of()).values().stream()
                .sorted(Comparator.comparingInt((ObligationChange c) -> c.obligation.sortOrder).thenComparing(c -> c.obligation.code))
                .map(c -> impactObligation(c, status, reader)).toList();
        return new ObligationChanges(list.apply(ObligationChange.Kind.ADDED), list.apply(ObligationChange.Kind.CHANGED),
                list.apply(ObligationChange.Kind.RETIRED));
    }

    private static ImpactObligation impactObligation(ObligationChange c, Statuses status, ProfileMatch reader) {
        Obligation o = c.obligation;
        return new ImpactObligation(DtoMapper.obligation(o, status.live(o.document)),
                reader == null ? null : reader.matches(o.applicability), c.changedAt, c.effectiveFrom,
                c.detail == null || !c.detail.has("fields") ? null : c.detail.get("fields"));
    }

    private static List<Obligation> changedObligations(List<ObligationChange> log) {
        return log.stream()
                .filter(c -> c.kind == ObligationChange.Kind.ADDED || c.kind == ObligationChange.Kind.CHANGED)
                .map(c -> c.obligation).filter(o -> !o.retired()).toList();
    }

    /** Each obligation once, in register order. */
    private static List<Obligation> union(List<Obligation> a, List<Obligation> b) {
        Map<Long, Obligation> byId = new LinkedHashMap<>();
        Stream.concat(a.stream(), b.stream()).forEach(o -> byId.putIfAbsent(o.id, o));
        return byId.values().stream().sorted(Comparator.comparingInt((Obligation o) -> o.sortOrder).thenComparing(o -> o.code)).toList();
    }

    /** The words of a duty that we read: title, plain wording, and the quote only once it is verified as RBI's. */
    private static String[] texts(Obligation o) {
        return new String[] { o.title, o.plain, com.eqomply.rbisimplify.document.DtoMapper.showsQuote(o) ? o.quote : null };
    }

    private static ImpactSignal signal(List<Obligation> obligations, Statuses status, Function<Obligation, Optional<String>> finder) {
        List<SignalBasis> basis = new ArrayList<>();
        for (Obligation o : obligations)
            finder.apply(o).ifPresent(words -> basis.add(new SignalBasis(o.code, o.title, o.para,
                    DtoMapper.obligation(o, status.live(o.document)).sourceTag(), words)));
        return new ImpactSignal(!basis.isEmpty(), OUR_READING, basis);
    }

    private static boolean aiParts(Document d, ObligationChanges changed, ImpactSignal... signals) {
        // An AI line that passed the automatic checks is still the AI's words.
        Set<String> ai = Set.of(SourceTag.Kind.AI_UNCHECKED.name(), SourceTag.Kind.AUTO_CHECKED.name());
        boolean aiObligation = Stream.of(changed.added(), changed.changed(), changed.retired()).flatMap(List::stream)
                .anyMatch(o -> ai.contains(o.obligation().sourceTag().kind()));
        boolean aiBasis = Arrays.stream(signals).flatMap(s -> s.basis().stream()).anyMatch(b -> ai.contains(b.sourceTag().kind()));
        return "ai".equals(d.summaryKind) || d.aiChanges != null || aiObligation || aiBasis;
    }
}
