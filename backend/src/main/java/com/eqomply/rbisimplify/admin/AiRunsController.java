package com.eqomply.rbisimplify.admin;

import com.eqomply.rbisimplify.ai.AiRunLog;
import com.eqomply.rbisimplify.ai.ShadowCandidates;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.jobs.AiSimplifyJob;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import com.eqomply.rbisimplify.jobs.JobRunner;
import com.eqomply.rbisimplify.jobs.JobView;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** A document's AI readings, and its shadow run waiting for an editor: compare, promote or discard. */
@RestController
@RequestMapping("/api/admin/documents/{code}")
public class AiRunsController {
    static final int MAX_RUNS = 50;

    private final DocumentRepository documents;
    private final AiRunLog runs;
    private final ShadowCandidates candidates;
    private final JobRunner jobs;

    public AiRunsController(DocumentRepository documents, AiRunLog runs, ShadowCandidates candidates, JobRunner jobs) {
        this.documents = documents; this.runs = runs; this.candidates = candidates; this.jobs = jobs;
    }

    /** The document's AI readings, newest first (at most 50). */
    @GetMapping("/ai-runs")
    public List<AiRunLog.View> aiRuns(@PathVariable String code) {
        long id = documents.findByCode(code).orElseThrow(() -> new NotFoundException("Document " + code)).id;
        return runs.forDocument(id, MAX_RUNS);
    }

    /** The waiting shadow run's duties against the live ones; empty lists when none is waiting. */
    @GetMapping("/candidates")
    public ShadowCandidates.Diff candidates(@PathVariable String code) {
        return candidates.diff(code);
    }

    /** Applies the waiting shadow run to the register, keeping codes where duties match. 409 when it can't. */
    @PostMapping("/candidates/promote")
    public ShadowCandidates.Result promote(@PathVariable String code, Authentication a) {
        return candidates.promote(code, a.getName());
    }

    /** Drops the waiting shadow run's duties. */
    @PostMapping("/candidates/discard")
    public ShadowCandidates.Result discard(@PathVariable String code, Authentication a) {
        return candidates.discard(code, a.getName());
    }

    /** Starts a shadow run of this one document (the simplify job with shadow=true). Costs AI credits. */
    @PostMapping("/shadow-run")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public JobView shadowRun(@PathVariable String code, Authentication a) {
        documents.findByCode(code).orElseThrow(() -> new NotFoundException("Document " + code));
        return jobs.start(AiSimplifyJob.ID, Trigger.MANUAL, a.getName(),
                Map.of(AiSimplifyJob.SHADOW, "true", AiSimplifyJob.DOCUMENTS, code));
    }
}
