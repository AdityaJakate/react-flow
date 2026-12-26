package com.eqomply.rbisimplify.admin;

import com.eqomply.rbisimplify.admin.DocumentEditService.DocumentForm;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.ingest.InboxItem;
import com.eqomply.rbisimplify.ingest.InboxItemRepository;
import com.eqomply.rbisimplify.ingest.rbi.RbiImportService;
import com.eqomply.rbisimplify.ai.AiSimplifyService;
import com.eqomply.rbisimplify.common.ConflictException;
import com.eqomply.rbisimplify.common.ServerFailureException;
import com.eqomply.rbisimplify.jobs.AiSimplifyJob;
import com.eqomply.rbisimplify.jobs.JobResult;
import com.eqomply.rbisimplify.jobs.JobResult.Outcome;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import com.eqomply.rbisimplify.jobs.JobRunner;
import com.eqomply.rbisimplify.jobs.JobView;
import com.eqomply.rbisimplify.jobs.RbiImportJob;
import com.eqomply.rbisimplify.jobs.RssIngestJob;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final DocumentRepository documents;
    private final DocumentEditService edits;
    private final InboxItemRepository inbox;
    private final JobRunner jobs;
    private final RbiImportService rbiImport;
    private final AiSimplifyService ai;
    private final AuditLogRepository audit;

    public AdminController(DocumentRepository documents, DocumentEditService edits, InboxItemRepository inbox,
                           JobRunner jobs, RbiImportService rbiImport, AiSimplifyService ai, AuditLogRepository audit) {
        this.documents = documents; this.edits = edits; this.inbox = inbox; this.jobs = jobs; this.rbiImport = rbiImport; this.ai = ai; this.audit = audit;
    }

    public record DocRow(String code, String type, String title, java.time.LocalDate issuedOn, String status, boolean published, Instant updatedAt) {}

    @GetMapping("/documents")
    @Transactional(readOnly = true)
    public List<DocRow> list() {
        return documents.findAllByOrderByIssuedOnDesc().stream()
                .map(d -> new DocRow(d.code, d.docType, d.title, d.issuedOn, d.status, d.published, d.updatedAt)).toList();
    }

    @GetMapping("/documents/{code}")
    @Transactional(readOnly = true)
    public DocumentForm get(@PathVariable String code) {
        return DocumentEditService.form(documents.findByCode(code).orElseThrow(() -> new NotFoundException("Document " + code)));
    }

    @PostMapping("/documents")
    public DocumentForm create(@Valid @RequestBody DocumentForm f, Authentication a) {
        return DocumentEditService.form(edits.create(f, a.getName()));
    }

    @PutMapping("/documents/{code}")
    public DocumentForm update(@PathVariable String code, @Valid @RequestBody DocumentForm f, Authentication a) {
        return DocumentEditService.form(edits.update(code, f, a.getName()));
    }

    @DeleteMapping("/documents/{code}")
    public Map<String, String> delete(@PathVariable String code, Authentication a) {
        edits.delete(code, a.getName());
        return Map.of("deleted", code);
    }

    public record InboxRow(Long id, String feed, String title, String link, Instant publishedAt, String status, String documentCode) {}

    @GetMapping("/inbox")
    @Transactional(readOnly = true)
    public List<InboxRow> inbox(@RequestParam(defaultValue = "NEW") String status) {
        List<InboxItem> items = "ALL".equals(status) ? inbox.findTop200ByOrderByPublishedAtDesc()
                : inbox.findByStatusOrderByPublishedAtDesc(InboxItem.Status.valueOf(status));
        return items.stream().map(i -> new InboxRow(i.id, i.feed.name, i.title, i.link, i.publishedAt, i.status.name(),
                i.document == null ? null : i.document.code)).toList();
    }

    /**
     * Reads the feeds now and answers feed name to new items, or to why that feed failed. 409 while a run of the feeds
     * is going; 500 when the run failed before any feed was read, such as with the database down.
     */
    @PostMapping("/inbox/refresh")
    public Map<String, Object> refresh(Authentication a) {
        JobResult result = jobs.runAndWait(RssIngestJob.ID, Trigger.MANUAL, a.getName());
        if (result.outcome() == Outcome.FAILED && result.details().isEmpty()) {
            throw new ServerFailureException("Reading the feeds failed: " + result.error());
        }
        return result.details();
    }

    /** Where reading RBI's pages stands: documents with text, without, and failed; the next notification id to try. */
    @GetMapping("/import/rbi")
    public Map<String, Object> rbiImportStatus() { return rbiImport.status(); }

    /** Starts reading RBI's pages in the background now, instead of waiting for the nightly run. */
    @PostMapping("/import/rbi")
    public Map<String, Object> rbiImportStart(Authentication a) { return startWithStatus(RbiImportJob.ID, a, rbiImport::status); }

    @GetMapping("/ai/simplify")
    public Map<String, Object> aiStatus() { return ai.status(); }

    /** Starts AI simplification of documents that have full text, up to the per-run limit. Costs API credits. */
    @PostMapping("/ai/simplify")
    public Map<String, Object> aiStart(Authentication a) { return startWithStatus(AiSimplifyJob.ID, a, ai::status); }

    /**
     * Starts a job by hand through the shared runner and answers as these endpoints always have: the service's
     * status plus started, false when the job was already running or can't run here. running comes from the runner,
     * which knows about a run before the service has begun it.
     */
    private Map<String, Object> startWithStatus(String jobId, Authentication a, Supplier<Map<String, Object>> status) {
        boolean started = true;
        JobView job;
        try {
            job = jobs.start(jobId, Trigger.MANUAL, a.getName());
        } catch (ConflictException busyOrUnavailable) {
            started = false;
            job = jobs.view(jobId);
        }
        Map<String, Object> s = new LinkedHashMap<>(status.get());
        s.put("running", job.running());
        s.put("started", started);
        return s;
    }

    @PostMapping("/inbox/{id}/status")
    @Transactional
    public InboxRow setStatus(@PathVariable Long id, @RequestBody Map<String, String> body) {
        InboxItem i = inbox.findById(id).orElseThrow(() -> new NotFoundException("Inbox item " + id));
        i.status = InboxItem.Status.valueOf(body.getOrDefault("status", "IGNORED"));
        String code = body.get("documentCode");
        if (code != null) i.document = documents.findByCode(code).orElse(null);
        return new InboxRow(i.id, i.feed.name, i.title, i.link, i.publishedAt, i.status.name(), i.document == null ? null : i.document.code);
    }

    @GetMapping("/audit")
    @Transactional(readOnly = true)
    public List<AuditLog> audit() { return audit.findTop100ByOrderByAtDesc(); }
}
