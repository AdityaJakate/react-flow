package com.eqomply.rbisimplify.jobs;

import java.time.Instant;
import java.util.List;

/** A job as GET /api/admin/jobs shows it. runs holds finished runs, newest first; a run going now is currentRun. */
public record JobView(String id, String name, String description, String cron, String scheduleText, Instant nextRunAt,
                      boolean scheduled, boolean available, String unavailableReason, boolean costsCredits,
                      boolean running, JobRun currentRun, List<JobRun> runs) {

    /** nextRunAt only when the schedule will actually fire it: schedule on and able to run here. */
    static JobView of(ScheduledJob job, boolean running, JobRun current, List<JobRun> runs, Instant now) {
        String unavailable = job.unavailableReason().orElse(null);
        Instant next = job.scheduled() && unavailable == null ? Schedules.nextRun(job.cron(), now).orElse(null) : null;
        return new JobView(job.id(), job.name(), job.description(), job.cron(), Schedules.describe(job.cron()), next,
                job.scheduled(), unavailable == null, unavailable, job.costsCredits(), running, current, runs);
    }
}
