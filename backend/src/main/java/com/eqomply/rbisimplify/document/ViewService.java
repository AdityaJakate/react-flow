package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.applicability.ApplicabilityEngine;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.Dtos.*;
import com.eqomply.rbisimplify.entitytype.EntityType;
import com.eqomply.rbisimplify.entitytype.EntityTypeRepository;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.ObligationRepository;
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

    private final DocumentRepository documents;
    private final DocumentLinkRepository links;
    private final ComparisonRepository comparisons;
    private final ObligationRepository obligations;
    private final PenaltyRepository penalties;
    private final EntityTypeRepository entityTypes;
    private final ApplicabilityEngine engine;

    public ViewService(DocumentRepository documents, DocumentLinkRepository links, ComparisonRepository comparisons,
                       ObligationRepository obligations, PenaltyRepository penalties, EntityTypeRepository entityTypes,
                       ApplicabilityEngine engine) {
        this.documents = documents; this.links = links; this.comparisons = comparisons; this.obligations = obligations;
        this.penalties = penalties; this.entityTypes = entityTypes; this.engine = engine;
    }

    public View view(Map<String, Object> profile) {
        String typeCode = Objects.toString(profile.get("entityType"), null);
        EntityType type = typeCode == null ? null : entityTypes.findByCode(typeCode).orElse(null);
        boolean hasProfile = type != null;
        List<Document> docs = documents.findByPublishedTrueOrderByIssuedOnDesc();
        Set<String> applying = new HashSet<>();
        List<DocumentSummary> out = new ArrayList<>();
        for (Document d : docs) {
            boolean applies = hasProfile && engine.matches(d.applicability, profile);
            if (applies) applying.add(d.code);
            out.add(summary(d, applies, hasProfile ? reason(d, applies) : null));
        }
        List<ObligationView> obl = obligations.findAllByOrderBySortOrder().stream()
                .filter(o -> !hasProfile || (applying.contains(o.document.code) && engine.matches(o.applicability, profile)))
                .map(this::obligation).toList();
        List<PenaltyView> pen = penalties.findAllByOrderByOrderDateDesc().stream().map(this::penalty).toList();
        return new View(typeCode, type == null ? null : type.name, type == null || type.loaded, out, obl, pen);
    }

    public DocumentDetail detail(String code, Map<String, Object> profile) {
        Document d = documents.findByCode(code).filter(x -> x.published).orElseThrow(() -> new NotFoundException("Document " + code));
        boolean hasProfile = profile.get("entityType") != null;
        boolean applies = hasProfile && engine.matches(d.applicability, profile);
        List<LinkView> linkViews = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (DocumentLink l : links.findByFromOrderBySortOrder(d)) {
            if (!l.to.published) continue;
            seen.add(l.to.code);
            linkViews.add(new LinkView(l.relation, "out", l.to.code, l.to.docType, l.to.title, l.to.issuedOn, l.to.status));
        }
        for (DocumentLink l : links.findByTo(d)) {
            if (!l.from.published || seen.contains(l.from.code)) continue;
            linkViews.add(new LinkView(inverse(l.relation), "in", l.from.code, l.from.docType, l.from.title, l.from.issuedOn, l.from.status));
        }
        ComparisonView cmp = comparisons.findByDocument(d).map(c -> new ComparisonView(c.oldLabel, c.newLabel, c.line,
                c.rows.stream().map(r -> new ComparisonRowView(r.para, r.kind, r.oldText, r.newText, r.note)).toList())).orElse(null);
        return new DocumentDetail(
                summary(d, applies, hasProfile ? reason(d, applies) : null), d.preamble, d.summary, d.summaryKind, d.todos,
                d.versions.stream().map(v -> new VersionView(v.label, v.dated, v.note, v.current)).toList(),
                d.chapters.stream().map(c -> new ChapterView(c.code, c.name, c.ruleLabel, c.paragraphs.stream()
                        .map(p -> new ParagraphView(p.no, p.heading, p.body, p.plain, p.note, p.history, p.refs, p.changeLabel)).toList())).toList(),
                linkViews, cmp,
                obligations.findByDocumentOrderBySortOrder(d).stream()
                        .filter(o -> !hasProfile || (applies && engine.matches(o.applicability, profile))).map(this::obligation).toList(),
                penalties.findByDocumentOrderByOrderDateDesc(d).stream().map(this::penalty).toList(),
                d.aiChanges, penaltyNotes(d), "Done".equals(d.aiStatus) ? d.aiModel : null);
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

    private static String inverse(String relation) {
        return switch (relation) {
            case "Changes" -> "Changed by";
            case "Changed by" -> "Changes";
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

    static DocumentSummary summary(Document d, boolean applies, String reason) {
        return new DocumentSummary(d.code, d.docType, d.title, d.shortTitle, d.refNo, d.issuedOn, d.effectiveText, d.status,
                d.addressee, d.line, d.sourceUrl, d.actionLabel,
                d.deadlineOn == null ? null : new Deadline(d.deadlineOn, d.deadlineWhat), applies, reason,
                d.listing == null ? null : d.listing.label(), d.listing == null ? null : d.listing.url);
    }

    private ObligationView obligation(Obligation o) {
        return new ObligationView(o.code, o.document.code, o.document.shortTitle != null ? o.document.shortTitle : o.document.title,
                o.para, o.title, o.plain, o.quote, o.steps, o.priority, o.dueOn, o.source);
    }

    private PenaltyView penalty(Penalty p) {
        return new PenaltyView(p.code, p.orderDate, p.pressDate, p.pressUrl, p.entityName, p.amountLakh, p.finding,
                p.document == null ? null : p.document.code,
                p.document == null ? null : (p.document.shortTitle != null ? p.document.shortTitle : p.document.title),
                p.para, p.ruleNote, p.steps);
    }

    public static Map<String, Long> countBy(List<DocumentSummary> docs) {
        return docs.stream().collect(Collectors.groupingBy(DocumentSummary::type, Collectors.counting()));
    }
}
