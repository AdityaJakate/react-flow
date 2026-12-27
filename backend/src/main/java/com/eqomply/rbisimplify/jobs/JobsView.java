package com.eqomply.rbisimplify.jobs;

import java.util.List;

/** The body of GET /api/admin/jobs. scheduledRunsOn is false when nothing runs by itself, as in dev mode. */
public record JobsView(boolean scheduledRunsOn, List<JobView> jobs) {
    static JobsView of(List<JobView> jobs) {
        return new JobsView(jobs.stream().anyMatch(JobView::scheduled), jobs);
    }
}
