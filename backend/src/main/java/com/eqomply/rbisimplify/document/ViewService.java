package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.applicability.ApplicabilityEngine;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.DocumentStatusService.Statuses;
import com.eqomply.rbisimplify.document.Dtos.*;
import com.eqomply.rbisimplify.entitytype.EntityType;
import com.eqomply.rbisimplify.entitytype.EntityTypeRepository;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.ObligationChange;
import com.eqomply.rbisimplify.obligation.ObligationChangeRepository;
import com.eqomply.rbisimplify.obligation.ObligationRepository;
import com.eqomply.rbisimplify.obligation.Register;
import com.eqomply.rbisimplify.penalty.Penalty;
import com.eqomply.rbisimplify.penalty.PenaltyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class ViewService {
    private static final String NOT_COVERED = "It does not cover the entity type you chose.";
    static final String TAKES_EFFECT = "Takes effect";

    private final DocumentRepository documents;
    private final DocumentLinkRepository links;
    private final ComparisonRepository comparisons;
    private final ObligationRepository obligations;
    private final ObligationChangeRepository changes;
    private final PenaltyRepository penalties;
    private final EntityTypeRepository entityTypes;
    private final ApplicabilityEngine engine;
    private final DocumentStatusService statuses;

    public ViewService(DocumentRepository documents, DocumentLinkRepository links, ComparisonRepository comparisons,
                       ObligationRepository obligations, ObligationChangeRepository changes, PenaltyRepository penalties,
                       EntityTypeRepository entityTypes, ApplicabilityEngine engine, DocumentStatusService statuses) {
        this.documents = documents; this.links = links; this.comparisons = comparisons; this.obligations = obligations;
        this.changes = changes; this.penalties = penalties; this.entityTypes = entityTypes; this.engine = engine;
        this.statuses = statuses;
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
        boolean hasProfile = type != null;
        Statuses status = statuses.all();
        List<Document> docs = documents.findByPublishedTrueOrderByIssuedOnDesc();
        Set<String> applying = new HashSet<>();
        List<DocumentSummary> out = new ArrayList<>();
        List<TakesEffectEvent> events = new ArrayList<>();
        for (Document d : docs) {
            boolean applies = hasProfile && engine.matches(d.applicability, profile);
            if (applies) applying.add(d.code);
            ComputedStatus s = status.of(d);
            out.add(DtoMapper.summary(d, s, applies, hasProfile ? reason(d, applies) : null));
            if ((!hasProfile || applies) && s.kind() == DocumentStatus.IN_FORCE_FROM)
                events.add(new TakesEffectEvent(d.code, DtoMapper.shortTitle(d), null, TAKES_EFFECT, d.effectiveOn));
        }
        List<ObligationView> obl = new ArrayList<>();
        for (Obligation o : obligations.findAllByOrderBySortOrder()) {
            if (!o.document.published) continue;
            if (hasProfile && !(applying.contains(o.document.code) && engine.matches(o.applicability, profile))) continue;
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
        Document d = documents.findByCode(code).filter(x -> x.published).orElseThrow(() -> new NotFoundException("Document " + code));
        boolean hasProfile = profile.get("entityType") != null;
        boolean applies = hasProfile && engine.matches(d.applicability, profile);
        Statuses status = statuses.all();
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
                DtoMapper.summary(d, own, applies, hasProfile ? reason(d, applies) : null), d.preamble, d.summary, d.summaryKind, d.todos,
                d.versions.stream().map(v -> new VersionView(v.label, v.dated, v.note, v.current)).toList(),
                d.chapters.stream().map(c -> new ChapterView(c.code, c.name, c.ruleLabel, c.paragraphs.stream()
                        .map(p -> new ParagraphView(p.no, p.heading, p.body, p.plain, p.note, p.history, p.refs, p.changeLabel)).toList())).toList(),
                linkViews, cmp,
                obligations.findByDocumentOrderBySortOrder(d).stream()
                        .filter(o -> !o.retired())
                        .filter(o -> !hasProfile || (applies && engine.matches(o.applicability, profile)))
                        .map(o -> DtoMapper.obligation(o, own.live())).toList(),
                penalties.findByDocumentOrderByOrderDateDesc(d).stream().map(this::penalty).toList(),
                d.aiChanges, penaltyNotes(d), "Done".equals(d.aiStatus) ? d.aiModel : null, changes(d));
    }

    /** Changes to the register that this document caused, newest first. */
    public List<ChangeView> changes(String code) {
        Document d = documents.findByCode(code).filter(x -> x.published).orElseThrow(() -> new NotFoundException("Document " + code));
        return changes(d);
    }

    private List<ChangeView> changes(Document d) {
        return changes.findByDocumentNewestFirst(d).stream().map(ViewService::change).toList();
    }

    private static ChangeView change(ObligationChange c) {
        return new ChangeView(c.obligation.code, c.obligation.title, c.kind.dbValue(), c.effectiveFrom, c.changedAt,
                c.detail == null || !c.detail.has("fields") ? null : c.detail.get("fields"));
    }

    private static LinkView link(String relation, String direction, Document other, Statuses status) {
        ComputedStatus s = status.of(other);
        return new LinkView(relation, direction, other.code, other.docType, other.title, other.issuedOn, s.label(), s.kind().name());
    }

    private static List<PenaltyNote> penaltyNotes(Document d) {
        List<PenaltyNote> out = new ArrayList<>();
        if (d.aiPenalties == null || !d.aiPenalties.isArray()) return out;
        for (var n : d.aiPenalties) {
            List<String> paras = new ArrayList<>();
            n.path("paras").forEach(p -> paras.add(p.asText()));
            out.add(new PenaltyNote(n.path("text").asText(), paras));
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

    private static String reason(Document d, boolean applies) {
        if (applies) return d.reason;
        return d.notReason != null ? d.notReason : NOT_COVERED;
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
