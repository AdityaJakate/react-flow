package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** The admin's Scheduled jobs page: every job with its schedule and recent runs, and Run now. */
@RestController
@RequestMapping("/api/admin/jobs")
public class JobsController {
    private final JobRunner runner;

    public JobsController(JobRunner runner) { this.runner = runner; }

    @GetMapping
    public JobsView list() { return JobsView.of(runner.views()); }

    /** Starts a run in the background. 409 when it is already running or can't run on this server, 404 for an unknown id. */
    @PostMapping("/{id}/run")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public JobView run(@PathVariable String id, Authentication user) {
        return runner.start(id, Trigger.MANUAL, user.getName());
    }
}
