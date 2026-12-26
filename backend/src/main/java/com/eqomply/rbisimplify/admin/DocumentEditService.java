package com.eqomply.rbisimplify.admin;

import com.eqomply.rbisimplify.applicability.ApplicabilityEngine;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.common.RbiDates;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.document.EndKind;
import com.eqomply.rbisimplify.obligation.ObligationChangeLog;
import com.eqomply.rbisimplify.events.DocumentPublishedEvent;
import com.eqomply.rbisimplify.regulator.RegulatorRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class DocumentEditService {
    private static final Pattern CODE = Pattern.compile("[A-Za-z0-9_-]{2,60}");

    private final DocumentRepository documents;
    private final RegulatorRepository regulators;
    private final ApplicabilityEngine engine;
    private final AuditLogRepository audit;
    private final ApplicationEventPublisher events;
    private final ObjectMapper mapper;
    private final ObligationChangeLog changeLog;

    public DocumentEditService(DocumentRepository documents, RegulatorRepository regulators, ApplicabilityEngine engine,
                               AuditLogRepository audit, ApplicationEventPublisher events, ObjectMapper mapper,
                               ObligationChangeLog changeLog) {
        this.documents = documents; this.regulators = regulators; this.engine = engine; this.audit = audit;
        this.events = events; this.mapper = mapper; this.changeLog = changeLog;
    }

    /**
     * The fields an editor can change. Chapters, links and comparisons come from seed packs for now.
     * {@code status} is the free-text status note; the status readers see is computed from {@code effectiveOn},
     * {@code endKind} ("Withdrawn", "Superseded" or "Repealed"), {@code endedOn} and {@code endedByCode}.
     */
    public record DocumentForm(@NotBlank String code, @NotBlank String type, @NotBlank String title, String shortTitle,
                               String refNo, @NotNull LocalDate issuedOn, String effectiveText, String status,
                               String addressee, String line, String sourceUrl, List<String> summary, List<String> todos,
                               JsonNode applicability, String reason, String notReason, LocalDate deadlineOn,
                               String deadlineWhat, boolean published,
                               LocalDate effectiveOn, String endKind, LocalDate endedOn, String endedByCode) {}

    public static DocumentForm form(Document d) {
        return new DocumentForm(d.code, d.docType, d.title, d.shortTitle, d.refNo, d.issuedOn, d.effectiveText, d.status,
                d.addressee, d.line, d.sourceUrl, d.summary, d.todos, d.applicability, d.reason, d.notReason,
                d.deadlineOn, d.deadlineWhat, d.published,
                d.effectiveOn, d.endKind == null ? null : d.endKind.dbValue(), d.endedOn, d.endedBy == null ? null : d.endedBy.code);
    }

    @Transactional
    public Document create(DocumentForm f, String actor) {
        if (!CODE.matcher(f.code()).matches()) throw new IllegalArgumentException("Code may use letters, digits, - and _ only");
        if (documents.findByCode(f.code()).isPresent()) throw new IllegalArgumentException("A document with code " + f.code() + " exists");
        Document d = new Document();
        d.regulator = regulators.findByCode("RBI").orElseThrow(() -> new NotFoundException("Regulator RBI"));
        apply(d, f);
        d = documents.save(d);
        log(actor, "create", d);
        changeLog.retireForEndedDocument(d, actor);
        return d;
    }

    @Transactional
    public Document update(String code, DocumentForm f, String actor) {
        Document d = documents.findByCode(code).orElseThrow(() -> new NotFoundException("Document " + code));
        apply(d, f);
        log(actor, "update", d);
        changeLog.retireForEndedDocument(d, actor);
        return d;
    }

    @Transactional
    public void delete(String code, String actor) {
        Document d = documents.findByCode(code).orElseThrow(() -> new NotFoundException("Document " + code));
        documents.delete(d);
        AuditLog a = new AuditLog();
        a.actor = actor; a.action = "delete"; a.entity = "document"; a.entityId = code;
        audit.save(a);
    }

    private void apply(Document d, DocumentForm f) {
        engine.validate(f.applicability());
        d.code = f.code(); d.docType = f.type(); d.title = f.title(); d.shortTitle = blank(f.shortTitle()); d.refNo = blank(f.refNo());
        d.issuedOn = f.issuedOn(); d.effectiveText = blank(f.effectiveText()); d.status = blank(f.status());
        d.addressee = blank(f.addressee()); d.line = blank(f.line()); d.sourceUrl = safeUrl(f.sourceUrl());
        d.summary = f.summary() == null ? List.of() : f.summary().stream().filter(s -> !s.isBlank()).toList();
        d.todos = f.todos() == null ? List.of() : f.todos().stream().filter(s -> !s.isBlank()).toList();
        d.applicability = f.applicability() == null || f.applicability().isNull() ? null : f.applicability();
        d.reason = blank(f.reason()); d.notReason = blank(f.notReason());
        d.deadlineOn = f.deadlineOn(); d.deadlineWhat = blank(f.deadlineWhat()); d.published = f.published();
        d.effectiveOn = f.effectiveOn() != null ? f.effectiveOn() : RbiDates.effectiveOn(d.docType, d.effectiveText, d.issuedOn);
        d.updatedAsOnDate = RbiDates.updatedAsOn(d.updatedAsOn, d.status);
        applyEnd(d, f);
    }

    private void applyEnd(Document d, DocumentForm f) {
        String kind = blank(f.endKind());
        d.endKind = kind == null ? null : EndKind.fromDb(kind);
        d.endedOn = d.endKind == null ? null : f.endedOn();
        String by = d.endKind == null ? null : blank(f.endedByCode());
        if (by != null && by.equals(d.code)) throw new IllegalArgumentException("A document cannot end itself");
        d.endedBy = by == null ? null : documents.findByCode(by)
                .orElseThrow(() -> new IllegalArgumentException("No document has the code " + by));
    }

    private void log(String actor, String action, Document d) {
        AuditLog a = new AuditLog();
        a.actor = actor; a.action = action; a.entity = "document"; a.entityId = d.code;
        a.detail = mapper.createObjectNode().put("title", d.title).put("published", d.published);
        audit.save(a);
        if (d.published) events.publishEvent(new DocumentPublishedEvent(d.code, action));
    }

    private static String blank(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    private static String safeUrl(String s) {
        String v = blank(s);
        if (v == null) return null;
        if (!v.startsWith("https://")) throw new IllegalArgumentException("The source link must start with https://");
        return v;
    }
}
