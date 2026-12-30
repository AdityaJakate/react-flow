package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;

/**
 * Every timed trigger in the app lives here, and each goes through {@link JobRunner} so a scheduled run and a run
 * by hand can never overlap. A job whose schedule is off, or that can't run on this server, is never fired from here.
 * Scheduled runs happen on Spring's single scheduler thread and wait for each other, so the nightly AI run starts
 * only after a long RBI import has finished.
 */
@Component
public class JobScheduler {
    /** A new install fills itself from RBI's pages without anyone pressing a button, once the app has settled. */
    static final Duration FIRST_IMPORT_DELAY = Duration.ofMinutes(1);

    private final JobRunner runner;
    private final TaskScheduler tasks;
    private final Clock clock;

    public JobScheduler(JobRunner runner, TaskScheduler tasks, Clock clock) {
        this.runner = runner; this.tasks = tasks; this.clock = clock;
    }

    @Scheduled(cron = "${app.ingest.cron:0 0 */6 * * *}", zone = Schedules.ZONE_ID)
    void rssIngest() { onSchedule(RssIngestJob.ID); }

    @Scheduled(cron = "${app.rbi-import.cron:0 30 1 * * *}", zone = Schedules.ZONE_ID)
    void rbiImport() { onSchedule(RbiImportJob.ID); }

    @Scheduled(cron = "${app.ai.cron:0 30 3 * * *}", zone = Schedules.ZONE_ID)
    void aiSimplify() { onSchedule(AiSimplifyJob.ID); }

    @Scheduled(cron = ApplyAmendmentsJob.CRON, zone = Schedules.ZONE_ID)
    void applyAmendments() { onSchedule(ApplyAmendmentsJob.ID); }

    @Scheduled(cron = ReadDefinedTermsJob.CRON, zone = Schedules.ZONE_ID)
    void readDefinedTerms() { onSchedule(ReadDefinedTermsJob.ID); }

    @Scheduled(cron = DeleteReportContactsJob.CRON, zone = Schedules.ZONE_ID)
    void deleteReportContacts() { onSchedule(DeleteReportContactsJob.ID); }

    /** The first import runs on its own thread, so it never holds up the scheduler. */
    @EventListener(ApplicationReadyEvent.class)
    void firstImport() {
        if (!runner.runsOnSchedule(RbiImportJob.ID)) return;
        tasks.schedule(() -> runner.start(RbiImportJob.ID, Trigger.STARTUP, null), clock.instant().plus(FIRST_IMPORT_DELAY));
    }

    /** Runs on the scheduler's thread until the job is done, keeping scheduled runs one after another. */
    void onSchedule(String jobId) {
        if (runner.runsOnSchedule(jobId)) runner.runAndWait(jobId, Trigger.SCHEDULE, null);
    }
}
