package com.eqomply.rbisimplify.jobs;

import java.time.Instant;

/** One run of a job, as the admin page shows it. finishedAt, outcome, summary and error are empty while it runs. */
public record JobRun(Trigger trigger, String triggeredBy, Instant startedAt, Instant finishedAt,
                     JobResult.Outcome outcome, String summary, String error) {

    public enum Trigger { SCHEDULE, MANUAL, STARTUP }

    static JobRun started(Trigger trigger, String triggeredBy, Instant at) {
        return new JobRun(trigger, triggeredBy, at, null, null, null, null);
    }

    JobRun finished(Instant at, JobResult result) {
        return new JobRun(trigger, triggeredBy, startedAt, at, result.outcome(), result.summary(), result.error());
    }
}
