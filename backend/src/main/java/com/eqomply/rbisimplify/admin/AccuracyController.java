package com.eqomply.rbisimplify.admin;

import com.eqomply.rbisimplify.common.ConflictException;
import com.eqomply.rbisimplify.golden.GoldenScoreService;
import com.eqomply.rbisimplify.jobs.GoldenScoreJob;
import com.eqomply.rbisimplify.jobs.JobResult;
import com.eqomply.rbisimplify.jobs.JobRun;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import com.eqomply.rbisimplify.jobs.JobRunner;
import com.eqomply.rbisimplify.jobs.JobView;
import com.eqomply.rbisimplify.obligation.GateState;
import com.eqomply.rbisimplify.obligation.TrustGate;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

/** Admin > Accuracy: the latest score against the hand-checked set, the trust gate, and Score now. */
@RestController
@RequestMapping("/api/admin/accuracy")
public class AccuracyController {
    private final GoldenScoreService scores;
    private final JobRunner jobs;
    private final TrustGate gate;

    public AccuracyController(GoldenScoreService scores, JobRunner jobs, TrustGate gate) {
        this.scores = scores; this.jobs = jobs; this.gate = gate;
    }

    /**
     * {@code latest}: the newest score (null before the first); {@code running}: a score is being worked out now;
     * {@code gate} and {@code metrics}: the trust gate; {@code goldenFiles}: hand-check files loaded;
     * {@code labelledByAi}: a file says an AI labelled it; {@code error}: why the last score run failed, when it did.
     */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Report(JsonNode latest, boolean running, GateState gate, TrustGate.Metrics metrics, int goldenFiles,
                         boolean labelledByAi, @JsonInclude(JsonInclude.Include.NON_NULL) String error) {}

    @GetMapping
    public Report report() {
        return report(jobs.view(GoldenScoreJob.ID));
    }

    /** Starts a score in the background and answers with the report as it is now (running true). */
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Report scoreNow(Authentication a) {
        JobView v;
        try {
            v = jobs.start(GoldenScoreJob.ID, Trigger.MANUAL, a.getName());
        } catch (ConflictException alreadyRunning) {
            v = jobs.view(GoldenScoreJob.ID);
        }
        return report(v);
    }

    private Report report(JobView job) {
        JsonNode latest = scores.latest().orElse(null);
        GoldenScoreService.SetInfo info = scores.setInfo();
        TrustGate.Metrics m = gate.metrics();
        return new Report(latest, job.running(), GateState.of(m), m, info.files(), info.labelledByAi(), lastError(job, latest));
    }

    /** The last score run's error, when it failed after the newest kept score. */
    static String lastError(JobView job, JsonNode latest) {
        if (job.runs().isEmpty()) return null;
        JobRun last = job.runs().get(0);
        if (last.outcome() != JobResult.Outcome.FAILED) return null;
        if (latest != null && latest.hasNonNull("ranAt") && last.finishedAt() != null
                && Instant.parse(latest.get("ranAt").asText()).isAfter(last.finishedAt())) return null;
        return last.error();
    }
}
