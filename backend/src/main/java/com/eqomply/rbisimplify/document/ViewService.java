package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.match.DocumentMatch;
import com.eqomply.rbisimplify.match.MatchService;
import com.eqomply.rbisimplify.match.ProfileMatch;
import com.fasterxml.jackson.databind.JsonNode;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.DocumentStatusService.Statuses;
import com.eqomply.rbisimplify.document.Dtos.*;
import com.eqomply.rbisimplify.entitytype.EntityType;
import com.eqomply.rbisimplify.entitytype.EntityTypeRepository;
import com.eqomply.rbisimplify.faq.FaqService;
import com.eqomply.rbisimplify.impact.NoticeKind;
import com.eqomply.rbisimplify.impact.ParagraphNotices;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.ObligationChange;
import com.eqomply.rbisimplify.obligation.ObligationChangeRepository;
import com.eqomply.rbisimplify.obligation.ObligationRepository;
import com.eqomply.rbisimplify.obligation.ParagraphIndex;
import com.eqomply.rbisimplify.obligation.Register;
import com.eqomply.rbisimplify.obligation.SummaryCheck;
import com.eqomply.rbisimplify.penalty.Penalty;
import com.eqomply.rbisimplify.penalty.PenaltyNoteKind;
import com.eqomply.rbisimplify.penalty.PenaltyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class ViewService {
    static final String TAKES_EFFECT = "Takes effect";

    private final DocumentRepository documents;
    private final DocumentLinkRepository links;
    private final ComparisonRepository comparisons;
    private final ObligationRepository obligations;
    private final ObligationChangeRepository changes;
    private final PenaltyRepository penalties;
    private final EntityTypeRepository entityTypes;
    private final MatchService matches;
    private final DocumentStatusService statuses;
    private final TextReadDates textReadDates;
    private final ParagraphNotices notices;
    private final FaqService faqs;
    private final ParagraphVersions paragraphVersions;
    private final com.eqomply.rbisimplify.successor.SuccessorLines successors;

    public ViewService(DocumentRepository documents, DocumentLinkRepository links, ComparisonRepository comparisons,
                       ObligationRepository obligations, ObligationChangeRepository changes, PenaltyRepository penalties,
                       EntityTypeRepository entityTypes, MatchService matches, DocumentStatusService statuses,
                       TextReadDates textReadDates, ParagraphNotices notices, FaqService faqs, ParagraphVersions paragraphVersions,
                       com.eqomply.rbisimplify.successor.SuccessorLines successors) {
        this.documents = documents; this.links = links; this.comparisons = comparisons; this.obligations = obligations;
        this.changes = changes; this.penalties = penalties; this.entityTypes = entityTypes; this.matches = matches;
        this.statuses = statuses; this.textReadDates = textReadDates; this.notices = notices;
        this.faqs = faqs; this.paragraphVersions = paragraphVersions; this.successors = successors;
    }

    /** Defined terms and carve-outs on obligation views (E5, E7); none when not set. */
    private volatile com.eqomply.rbisimplify.definition.TermViews termViews;
    private volatile com.eqomply.rbisimplify.carveout.CarveOutViews carveOutViews;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setStructureViews(com.eqomply.rbisimplify.definition.TermViews terms, com.eqomply.rbisimplify.carveout.CarveOutViews carveOuts) {
        this.termViews = terms; this.carveOutViews = carveOuts;
    }

    /** Each view with its carve-out, and with the terms it uses when {@code withTerms}. */
    private List<ObligationView> withStructure(List<ObligationView> views, boolean withTerms) {
        if (views.isEmpty() || (termViews == null && carveOutViews == null)) return views;
        List<String> codes = views.stream().map(ObligationView::code).toList();
        Map<String, List<com.eqomply.rbisimplify.document.Dtos.TermRef>> terms = withTerms && termViews != null ? termViews.ofDuties(codes) : Map.of();
        Map<String, com.eqomply.rbisimplify.document.Dtos.CarveOutView> carve = carveOutViews == null ? Map.of()
                : carveOutViews.views(views.size() > 2000 ? null : codes);
        return views.stream().map(v -> v.with(withTerms ? terms.getOrDefault(v.code(), List.of()) : null, carve.get(v.code()))).toList();
    }

    public View view(Map<String, Object> profile) {
        return view(profile, false);
    }

    /**
     * The register for one profile: obligations of live documents only, with "rules take effect" lines as events.
     * With {@code archive} every obligation is returned, including those of documents that no longer apply.
     */
    public View view(Map<String, Object> profile, boolean archive) {
        String typeCode = Objects.toString(profile.get("entityType"), null);
        EntityType type = typeCode == null ? null : entityTypes.findByCode(typeCode).orElse(null);
        ProfileMatch match = type == null ? null : matches.forProfile(profile).orElse(null);
        Statuses status = statuses.all();
        // Documents before obligations: each obligation's document is fetched eagerly, so loading the documents first
        // lets those come from the persistence context instead of one select per document.
        List<Document> docs = documents.findByPublishedTrueOrderByIssuedOnDesc();
        List<Obligation> all = obligations.findAllByOrderBySortOrder();
        Map<Long, List<JsonNode>> obligationRules = match == null ? Map.of() : currentRulesByDocument(all);
        Set<String> applying = new HashSet<>();
        List<DocumentSummary> out = new ArrayList<>();
        List<TakesEffectEvent> events = new ArrayList<>();
        for (Document d : docs) {
            DocumentMatch m = match == null ? null : match.match(d, obligationRules.getOrDefault(d.id, List.of()));
            boolean applies = m != null && m.applies();
            if (applies) applying.add(d.code);
            ComputedStatus s = status.of(d);
            out.add(DtoMapper.summary(d, s, match, m));
            if ((match == null || applies) && s.kind() == DocumentStatus.IN_FORCE_FROM)
                events.add(new TakesEffectEvent(d.code, DtoMapper.shortTitle(d), null, TAKES_EFFECT, d.effectiveOn));
        }
        List<ObligationView> obl = new ArrayList<>();
        Map<String, SuccessorView> wentTo = archive ? successors.all() : Map.of();
        for (Obligation o : all) {
            if (!o.document.published) continue;
            if (match != null && !(applying.contains(o.document.code) && match.matches(o.applicability))) continue;
            boolean live = status.live(o.document);
            if (archive || Register.counts(o, live))
                obl.add(DtoMapper.obligation(o, live, live && !o.retired() ? null : wentTo.get(o.code)));
            if (Register.takesEffectEvent(o, live)) events.add(new TakesEffectEvent(o.document.code, DtoMapper.shortTitle(o.document),
                    o.code, o.title, o.effectiveFrom != null ? o.effectiveFrom : o.document.effectiveOn));
        }
        events.sort(Comparator.comparing(TakesEffectEvent::on, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(TakesEffectEvent::documentCode));
        List<PenaltyView> pen = penalties.findAllByOrderByOrderDateDesc().stream().map(this::penalty).toList();
        return new View(typeCode, type == null ? null : type.name, type == null || type.loaded, out, withStructure(obl, false), pen, events);
    }

    public DocumentDetail detail(String code, Map<String, Object> profile) {
        return detail(code, profile, null);
    }

    /**
     * A document's detail worked out as on {@code asOn} (today when null): its status, its links' statuses, whether
     * each paragraph and change notice had come into force, and which amendments were in force by then. Recomputed
     * from the dates we hold; nothing is stored.
     */
    public DocumentDetail detail(String code, Map<String, Object> profile, LocalDate asOn) {
        Document d = published(code);
        ProfileMatch match = matches.forProfile(profile).orElse(null);
        List<Obligation> current = currentObligations(d);
        DocumentMatch m = match == null ? null : match.match(d, rules(current));
        boolean applies = m != null && m.applies();
        LocalDate today = statuses.today();
        Statuses status = statuses.all(asOn == null ? today : asOn);
        ComputedStatus own = status.of(d);
        List<LinkView> linkViews = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (DocumentLink l : links.findByFromOrderBySortOrder(d)) {
            if (!l.to.published) continue;
            seen.add(l.to.code);
            linkViews.add(link(l.relation, "out", l.to, status));
        }
        for (DocumentLink l : links.findByTo(d)) {
            if (!l.from.published || seen.contains(l.from.code)) continue;
            linkViews.add(link(inverse(l.relation), "in", l.from, status));
        }
        ComparisonView cmp = comparisons.findByDocument(d).map(c -> new ComparisonView(c.oldLabel, c.newLabel, c.line,
                c.rows.stream().map(r -> new ComparisonRowView(r.para, r.kind, r.oldText, r.newText, r.note)).toList())).orElse(null);
        boolean textAsOn = asOn != null && !asOn.equals(today);
        // Today's view shows the stored paragraphs' own text, so only the versions' dates are read, not their words again.
        List<StoredVersion> versions = textAsOn ? paragraphVersions.of(d.id) : paragraphVersions.headers(d.id);
        Map<Long, List<ParagraphNotice>> noticesById = notices.of(d, status);
        Map<String, String> amendmentTitles = amendmentTitles(versions);
        AsOnText text = textAsOn ? chaptersAsOn(d, versions, noticesById, asOn, amendmentTitles)
                : new AsOnText(chapters(d, noticesById, status.today(), versions, amendmentTitles), 0, 0, 0);
        List<Obligation> listed = current.stream().filter(o -> match == null || (applies && match.matches(o.applicability))).toList();
        Map<String, SuccessorView> wentTo = own.live() ? Map.of() : successors.forCodes(listed.stream().map(o -> o.code).toList());
        List<Obligation> retired = obligations.findByDocumentOrderBySortOrder(d).stream()
                .filter(o -> o.retired() && Obligation.RETIRED_AMENDED.equals(o.retiredReason))
                .sorted(Comparator.comparing((Obligation o) -> o.retiredAt).reversed()).toList();
        Map<String, SuccessorView> retiredTo = successors.forCodes(retired.stream().map(o -> o.code).toList());
        AsOnView asOnView = asOn(status.today(), today, linkViews).withText(textAsOn, text.changed(), text.deleted(), text.inserted(),
                VersionTimeline.firstDay(versions.stream().map(StoredVersion::timeline).toList()));
        return new DocumentDetail(
                DtoMapper.summary(d, own, match, m), d.preamble, d.summary, d.summaryKind, d.todos,
                d.versions.stream().map(v -> new VersionView(v.label, v.dated, v.note, v.current)).toList(),
                text.chapters(),
                linkViews, cmp,
                withStructure(listed.stream().map(o -> DtoMapper.obligation(o, own.live(), wentTo.get(o.code))).toList(), true),
                penalties.findByDocumentOrderByOrderDateDesc(d).stream().map(this::penalty).toList(),
                d.aiChanges, penaltyNotes(d), "Done".equals(d.aiStatus) ? d.aiModel : null, changes(d),
                textReadDates.of(d), asOnView, faqs.forDocument(d.id),
                "ai".equals(d.summaryKind) ? d.summaryCitations : List.of(),
                "ai".equals(d.summaryKind) ? SummaryCheck.of(d.summary, d.summaryCitations, ParagraphIndex.of(d)) : null,
                retired.stream().map(o -> DtoMapper.obligation(o, false, retiredTo.get(o.code))).toList());
    }

    /** The titles of the published amendments that made versions, by code. */
    private Map<String, String> amendmentTitles(List<StoredVersion> versions) {
        Map<String, String> out = new HashMap<>();
        for (StoredVersion v : versions) {
            for (String code : new String[]{v.amendmentCode(), StoredVersion.amendmentCodeOf(v.closedBy())}) {
                if (code == null || out.containsKey(code)) continue;
                out.put(code, documents.findByCode(code).filter(x -> x.published).map(DtoMapper::shortTitle).orElse(null));
            }
        }
        return out;
    }

    /** The chapters to show, and how many paragraphs changed, were deleted and were inserted after the day. */
    record AsOnText(List<ChapterView> chapters, int changed, int deleted, int inserted) {}

    /**
     * The text as it stood on {@code day}: for each paragraph, the version valid then, with the first change after it
     * (changed or deleted, and by whom). A paragraph not in force yet that day is left out (counted as inserted since).
     */
    AsOnText chaptersAsOn(Document d, List<StoredVersion> versions, Map<Long, List<ParagraphNotice>> noticesById, LocalDate day,
                          Map<String, String> amendmentTitles) {
        Map<Long, Paragraph> paragraphs = new HashMap<>();
        Map<String, Chapter> chapterByCode = new HashMap<>();
        for (Chapter c : d.chapters) {
            chapterByCode.put(c.code, c);
            for (Paragraph p : c.paragraphs) paragraphs.put(p.id, p);
        }
        record Shown(StoredVersion v, ParagraphView view) {}
        Map<String, List<Shown>> byChapter = new LinkedHashMap<>();
        Map<String, Integer> chapterSort = new HashMap<>();
        Map<String, String> chapterName = new HashMap<>();
        int changed = 0, deleted = 0, inserted = 0;
        // Before the earliest text we hold, that earliest text is shown, each paragraph marked not in force on the day.
        LocalDate first = VersionTimeline.firstDay(versions.stream().map(StoredVersion::timeline).toList());
        LocalDate pick = first != null && day.isBefore(first) ? first : day;
        for (var e : ParagraphVersions.byAddress(versions).entrySet()) {
            List<StoredVersion> vs = e.getValue();
            List<VersionTimeline.Version> line = vs.stream().map(StoredVersion::timeline).toList();
            StoredVersion v = vs.stream().filter(x -> x.validOn(pick)).findFirst().orElse(null);
            if (v == null) {
                if (vs.stream().anyMatch(x -> !x.empty() && x.validFrom().isAfter(pick))) inserted++;
                continue;
            }
            ChangedSince since = null;
            LocalDate deletedOn = null;
            if (v.validTo() != null) {
                VersionTimeline.Version next = VersionTimeline.nextAfter(line, pick);
                if (next != null && next.validFrom().equals(v.validTo())) {
                    String code = StoredVersion.amendmentCodeOf(next.madeBy());
                    since = new ChangedSince(v.validTo(), "changed", code == null ? StoredVersion.madeByKind(next.madeBy()) : "amendment", code,
                            code == null ? null : amendmentTitles.get(code));
                    changed++;
                } else {
                    String code = StoredVersion.amendmentCodeOf(v.closedBy());
                    since = new ChangedSince(v.validTo(), "deleted", code == null ? StoredVersion.madeByKind(v.closedBy()) : "amendment", code,
                            code == null ? null : amendmentTitles.get(code));
                    deletedOn = v.validTo();
                    deleted++;
                }
            }
            Paragraph p = v.paragraphId() == null ? null : paragraphs.get(v.paragraphId());
            if (p == null) for (StoredVersion x : vs) if (x.paragraphId() != null && paragraphs.containsKey(x.paragraphId())) p = paragraphs.get(x.paragraphId());
            boolean today = p != null && Objects.equals(p.body, v.body());
            List<ParagraphNotice> ns = p == null ? null : noticesById.get(p.id);
            LocalDate from = InForceOn.from(p == null ? null : p.effectiveFrom, d.effectiveOn, insertedOn(ns));
            boolean inForce = InForceOn.on(from, day) && v.validOn(day);
            ParagraphView view = new ParagraphView(v.no(), v.heading(), v.body(), today ? p.plain : null, p == null ? null : p.note,
                    p == null ? null : p.history, p == null ? List.of() : p.refs, p == null ? null : p.changeLabel, ns, from,
                    inForce, v.address(), versionInfo(v, vs.size(), amendmentTitles, true), since, deletedOn);
            byChapter.computeIfAbsent(v.chapterCode(), k -> new ArrayList<>()).add(new Shown(v, view));
            chapterSort.putIfAbsent(v.chapterCode(), v.chapterSort());
            chapterName.putIfAbsent(v.chapterCode(), v.chapterName());
        }
        List<String> order = new ArrayList<>(byChapter.keySet());
        order.sort(Comparator.comparingInt((String c) -> chapterByCode.containsKey(c) ? chapterByCode.get(c).sortOrder : chapterSort.getOrDefault(c, 0)));
        List<ChapterView> out = new ArrayList<>();
        for (String code : order) {
            List<Shown> shown = byChapter.get(code);
            shown.sort(Comparator.comparingInt((Shown x) -> x.v().sortOrder()).thenComparing(x -> x.v().id()));
            Chapter c = chapterByCode.get(code);
            out.add(new ChapterView(code, c != null ? c.name : chapterName.get(code), c == null ? null : c.ruleLabel,
                    shown.stream().map(Shown::view).toList()));
        }
        return new AsOnText(out, changed, deleted, inserted);
    }

    static VersionInfo versionInfo(StoredVersion v, int count, Map<String, String> amendmentTitles, boolean withEnd) {
        String code = v.amendmentCode();
        return new VersionInfo(v.validFrom(), withEnd ? v.validTo() : null, StoredVersion.madeByKind(v.madeBy()), code,
                code == null ? null : amendmentTitles.get(code), count);
    }

    /** GET /api/documents/{code}/paragraphs/history. */
    public ParagraphHistory paragraphHistory(String code, String address) {
        Document d = published(code);
        if (address == null || address.isBlank()) throw new IllegalArgumentException("Say which paragraph: address, such as c2/5.1.");
        List<StoredVersion> vs = paragraphVersions.of(d.id, address.strip());
        if (vs.isEmpty()) throw new NotFoundException("Paragraph " + address + " of " + code);
        Map<String, String> titles = amendmentTitles(vs);
        return new ParagraphHistory(d.code, address.strip(), vs.get(vs.size() - 1).no(), vs.stream().map(v -> new HistoryVersion(
                v.validFrom(), v.validTo(), StoredVersion.madeByKind(v.madeBy()), v.amendmentCode(),
                v.amendmentCode() == null ? null : titles.get(v.amendmentCode()), v.body(), v.sha(), v.sourceUrl(), v.fetchedAt())).toList());
    }

    static final String AS_ON_NOTE = "Worked out from the dates we hold; it is not a record of what this site showed on that date.";
    static final String CHANGED_BY = "Changed by";

    /** The day worked out for, with the documents that change this one split by whether they were in force by then. */
    static AsOnView asOn(LocalDate day, LocalDate today, List<LinkView> links) {
        List<LinkView> inForce = new ArrayList<>();
        List<LinkView> notYet = new ArrayList<>();
        for (LinkView l : links) {
            if (!CHANGED_BY.equals(l.relation())) continue;
            (InForceOn.on(l.effectiveOn(), day) ? inForce : notYet).add(l);
        }
        Comparator<LinkView> byDate = Comparator.comparing(LinkView::effectiveOn, Comparator.nullsLast(Comparator.<LocalDate>naturalOrder()))
                .thenComparing(LinkView::code);
        inForce.sort(byDate);
        notYet.sort(byDate);
        return new AsOnView(day, day.equals(today), AS_ON_NOTE, inForce, notYet);
    }

    /** Today's chapters, each paragraph with the version it is. */
    private static List<ChapterView> chapters(Document d, Map<Long, List<ParagraphNotice>> noticesByParagraph, LocalDate day,
                                              List<StoredVersion> versions, Map<String, String> amendmentTitles) {
        Map<Long, StoredVersion> byParagraph = new HashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        for (StoredVersion v : versions) {
            counts.merge(v.address(), 1, Integer::sum);
            if (v.paragraphId() != null && (v.validOn(day) || !byParagraph.containsKey(v.paragraphId()))) byParagraph.put(v.paragraphId(), v);
        }
        return d.chapters.stream().map(c -> new ChapterView(c.code, c.name, c.ruleLabel, c.paragraphs.stream()
                .map(p -> {
                    List<ParagraphNotice> notices = noticesByParagraph.get(p.id);
                    StoredVersion v = byParagraph.get(p.id);
                    ParagraphView base = paragraph(p, notices, InForceOn.from(p.effectiveFrom, d.effectiveOn, insertedOn(notices)), day);
                    if (v == null) return base;
                    return new ParagraphView(base.no(), base.heading(), base.text(), base.plain(), base.note(), base.history(), base.refs(),
                            base.changeLabel(), base.notices(), base.inForceFrom(), base.inForceOnDate(), v.address(),
                            versionInfo(v, counts.getOrDefault(v.address(), 1), amendmentTitles, false), null, null);
                })
                .toList())).toList();
    }

    /** The earliest date an amendment that inserted the paragraph comes into force; null when none did or none gives one. */
    static LocalDate insertedOn(List<ParagraphNotice> notices) {
        if (notices == null) return null;
        return notices.stream().filter(n -> NoticeKind.INSERTED.label().equals(n.kind()) && n.effectiveOn() != null)
                .map(ParagraphNotice::effectiveOn).min(Comparator.naturalOrder()).orElse(null);
    }

    private static ParagraphView paragraph(Paragraph p, List<ParagraphNotice> notices, LocalDate inForceFrom, LocalDate day) {
        return new ParagraphView(p.no, p.heading, p.body, p.plain, p.note, p.history, p.refs, p.changeLabel, notices,
                inForceFrom, InForceOn.on(inForceFrom, day));
    }

    /** A published document by code, or 404. */
    public Document published(String code) {
        return documents.findByCode(code).filter(x -> x.published).orElseThrow(() -> new NotFoundException("Document " + code));
    }

    /** The document's obligations that are not retired, in register order. */
    public List<Obligation> currentObligations(Document d) {
        return obligations.findByDocumentOrderBySortOrder(d).stream().filter(o -> !o.retired()).toList();
    }

    public static List<JsonNode> rules(Collection<Obligation> obligations) {
        return obligations.stream().map(o -> o.applicability).filter(Objects::nonNull).toList();
    }

    private static Map<Long, List<JsonNode>> currentRulesByDocument(List<Obligation> all) {
        Map<Long, List<JsonNode>> out = new HashMap<>();
        for (Obligation o : all)
            if (!o.retired() && o.applicability != null) out.computeIfAbsent(o.document.id, k -> new ArrayList<>()).add(o.applicability);
        return out;
    }

    /** Changes to the register that this document caused, newest first. */
    public List<ChangeView> changes(String code) {
        return changes(published(code));
    }

    public List<ChangeView> changes(Document d) {
        return changes.findByDocumentNewestFirst(d).stream().map(ViewService::change).toList();
    }

    private static ChangeView change(ObligationChange c) {
        return new ChangeView(c.obligation.code, c.obligation.title, c.kind.dbValue(), c.effectiveFrom, c.changedAt,
                c.detail == null || !c.detail.has("fields") ? null : c.detail.get("fields"));
    }

    private static LinkView link(String relation, String direction, Document other, Statuses status) {
        ComputedStatus s = status.of(other);
        return new LinkView(relation, direction, other.code, other.docType, other.title, other.issuedOn, s.label(), s.kind().name(),
                other.effectiveOn);
    }

    public static List<PenaltyNote> penaltyNotes(Document d) {
        List<PenaltyNote> out = new ArrayList<>();
        if (d.aiPenalties == null || !d.aiPenalties.isArray()) return out;
        for (var n : d.aiPenalties) {
            List<String> paras = new ArrayList<>();
            n.path("paras").forEach(p -> paras.add(p.asText()));
            String text = n.path("text").asText();
            out.add(new PenaltyNote(text, paras, PenaltyNoteKind.of(text).value()));
        }
        return out;
    }

    static String inverse(String relation) {
        return switch (relation) {
            case "Changes" -> "Changed by";
            case "Changed by" -> "Changes";
            case "Repeals" -> "Repealed by";
            case "Repealed by" -> "Repeals";
            case "Replaced" -> "Replaced by";
            case "Started as" -> "Became";
            case "Replaced by" -> "Replaced";
            case "Refers to" -> "Referred to by";
            case "Updated by" -> "Updates";
            default -> "Linked from: " + relation;
        };
    }

    private PenaltyView penalty(Penalty p) {
        return new PenaltyView(p.code, p.orderDate, p.pressDate, p.pressUrl, p.entityName, p.amountLakh, p.finding,
                p.document == null ? null : p.document.code,
                p.document == null ? null : DtoMapper.shortTitle(p.document),
                p.para, p.ruleNote, p.steps);
    }

    public static Map<String, Long> countBy(List<DocumentSummary> docs) {
        return docs.stream().collect(Collectors.groupingBy(DocumentSummary::type, Collectors.counting()));
    }
}
