package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** The admin's Scheduled jobs page: every job with its schedule and recent runs, and Run now. */
@RestController
@RequestMapping("/api/admin/jobs")
public class JobsController {
    private final JobRunner runner;

    public JobsController(JobRunner runner) { this.runner = runner; }

    @GetMapping
    public JobsView list() { return JobsView.of(runner.views()); }

    /**
     * Starts a run in the background. 409 when it is already running or can't run on this server, 404 for an unknown
     * id, 400 for an option the job doesn't take. Query parameters are the run's options, e.g. ai-simplify?shadow=true.
     */
    @PostMapping("/{id}/run")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public JobView run(@PathVariable String id, @RequestParam Map<String, String> options, Authentication user) {
        Map<String, String> own = new java.util.LinkedHashMap<>();
        // Parameters starting "_" are the browser's or Spring's own, such as the CSRF token, not the run's.
        options.forEach((k, v) -> { if (!k.startsWith("_")) own.put(k, v); });
        return own.isEmpty() ? runner.start(id, Trigger.MANUAL, user.getName()) : runner.start(id, Trigger.MANUAL, user.getName(), own);
    }
}
