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

    public ViewService(DocumentRepository documents, DocumentLinkRepository links, ComparisonRepository comparisons,
                       ObligationRepository obligations, ObligationChangeRepository changes, PenaltyRepository penalties,
                       EntityTypeRepository entityTypes, MatchService matches, DocumentStatusService statuses,
                       TextReadDates textReadDates, ParagraphNotices notices, FaqService faqs) {
        this.documents = documents; this.links = links; this.comparisons = comparisons; this.obligations = obligations;
        this.changes = changes; this.penalties = penalties; this.entityTypes = entityTypes; this.matches = matches;
        this.statuses = statuses; this.textReadDates = textReadDates; this.notices = notices;
        this.faqs = faqs;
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
        for (Obligation o : all) {
            if (!o.document.published) continue;
            if (match != null && !(applying.contains(o.document.code) && match.matches(o.applicability))) continue;
            boolean live = status.live(o.document);
            if (archive || Register.counts(o, live)) obl.add(DtoMapper.obligation(o, live));
            if (Register.takesEffectEvent(o, live)) events.add(new TakesEffectEvent(o.document.code, DtoMapper.shortTitle(o.document),
                    o.code, o.title, o.effectiveFrom != null ? o.effectiveFrom : o.document.effectiveOn));
        }
        events.sort(Comparator.comparing(TakesEffectEvent::on, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(TakesEffectEvent::documentCode));
        List<PenaltyView> pen = penalties.findAllByOrderByOrderDateDesc().stream().map(this::penalty).toList();
        return new View(typeCode, type == null ? null : type.name, type == null || type.loaded, out, obl, pen, events);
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
        return new DocumentDetail(
                DtoMapper.summary(d, own, match, m), d.preamble, d.summary, d.summaryKind, d.todos,
                d.versions.stream().map(v -> new VersionView(v.label, v.dated, v.note, v.current)).toList(),
                chapters(d, notices.of(d, status), status.today()),
                linkViews, cmp,
                current.stream()
                        .filter(o -> match == null || (applies && match.matches(o.applicability)))
                        .map(o -> DtoMapper.obligation(o, own.live())).toList(),
                penalties.findByDocumentOrderByOrderDateDesc(d).stream().map(this::penalty).toList(),
                d.aiChanges, penaltyNotes(d), "Done".equals(d.aiStatus) ? d.aiModel : null, changes(d),
                textReadDates.of(d), asOn(status.today(), today, linkViews), faqs.forDocument(d.id),
                "ai".equals(d.summaryKind) ? d.summaryCitations : List.of(),
                "ai".equals(d.summaryKind) ? SummaryCheck.of(d.summary, d.summaryCitations, ParagraphIndex.of(d)) : null);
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

    private static List<ChapterView> chapters(Document d, Map<Long, List<ParagraphNotice>> noticesByParagraph, LocalDate day) {
        return d.chapters.stream().map(c -> new ChapterView(c.code, c.name, c.ruleLabel, c.paragraphs.stream()
                .map(p -> {
                    List<ParagraphNotice> notices = noticesByParagraph.get(p.id);
                    return paragraph(p, notices, InForceOn.from(p.effectiveFrom, d.effectiveOn, insertedOn(notices)), day);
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
