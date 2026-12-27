package com.eqomply.rbisimplify.howitworks;

import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.howitworks.HowItWorks.Kind;
import com.eqomply.rbisimplify.howitworks.HowItWorks.Step;
import com.eqomply.rbisimplify.jobs.AiDutyPassJob;
import com.eqomply.rbisimplify.jobs.AiSimplifyJob;
import com.eqomply.rbisimplify.jobs.JobResult;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import com.eqomply.rbisimplify.jobs.JobRunner;
import com.eqomply.rbisimplify.jobs.RbiImportJob;
import com.eqomply.rbisimplify.jobs.RssIngestJob;
import com.eqomply.rbisimplify.jobs.ScheduledJob;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HowItWorksServiceTest {
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-27T06:00:00Z"), ZoneOffset.UTC);

    /** A job with a fixed schedule, inputs and outputs. */
    record Job(String id, String cron, boolean scheduled) implements ScheduledJob {
        @Override public String name() { return "Job " + id; }
        @Override public String description() { return "Does " + id + "."; }
        @Override public List<String> inputs() { return List.of("in " + id); }
        @Override public List<String> outputs() { return List.of("out " + id); }
        @Override public JobResult run() { return JobResult.succeeded("Ran " + id, null); }
    }

    static Step fixed(String id) {
        return new Step(id, id, Kind.TIMER, "", "", null, false, true, null, null, null, null, List.of(), List.of());
    }

    final List<ScheduledJob> jobs = List.of(new Job(RssIngestJob.ID, "0 0 */6 * * *", true), new Job(RbiImportJob.ID, "0 30 1 * * *", false),
            new Job(AiSimplifyJob.ID, "0 30 3 * * *", true), new Job(AiDutyPassJob.ID, Scheduled.CRON_DISABLED, false),
            new Job("extra-job", "0 0 2 * * *", true));
    final JobRunner runner = new JobRunner(jobs, mock(AuditLogRepository.class), CLOCK);
    final FixedSteps fixedSteps = mock(FixedSteps.class);

    HowItWorksService service() {
        Map<String, Step> all = new LinkedHashMap<>();
        for (String id : List.of(FixedSteps.TRUST_CHECK, FixedSteps.SORTING, FixedSteps.CROSSWALK, FixedSteps.RETURN_LINKS,
                FixedSteps.FAQ_LINKS, FixedSteps.EDITOR_REVIEW, FixedSteps.PUBLISHING, FixedSteps.WEEKLY_EMAIL, FixedSteps.READERS))
            all.put(id, fixed(id));
        when(fixedSteps.all()).thenReturn(all);
        return new HowItWorksService(runner, jobs, fixedSteps, List.of());
    }

    @Test
    void stepsFollowThePipelineWithAnUnknownJobBeforeTheEditorsReview() {
        List<String> ids = service().steps().stream().map(Step::id).toList();
        assertEquals(List.of("rss-ingest", "rbi-import", "ai-simplify", "trust-check", "sorting", "crosswalk", "return-links",
                "faq-links", "ai-duty-pass", "extra-job", "editor-review", "publishing", "weekly-email", "readers"), ids);
    }

    @Test
    void aJobStepCarriesItsLiveScheduleAndLastRun() {
        runner.runAndWait(RssIngestJob.ID, Trigger.SCHEDULE, null);
        Step rss = step(RssIngestJob.ID);
        assertEquals(RssIngestJob.ID, rss.jobId());
        assertEquals("0 0 */6 * * *", rss.cron());
        assertEquals("Every 6 hours.", rss.when());
        assertTrue(rss.scheduled());
        assertTrue(rss.available());
        assertEquals(Instant.parse("2026-12-27T06:30:00Z"), rss.nextRunAt(), "12:00 IST is 06:30 UTC");
        assertEquals("Ran rss-ingest", rss.lastRun().summary());
        assertEquals(List.of("in rss-ingest"), rss.inputs());
        assertEquals(List.of("out rss-ingest"), rss.outputs());
        assertNull(step(RbiImportJob.ID).lastRun());
    }

    @Test
    void saysWhenAJobRunsOnlyByHand() {
        Step pass = step(AiDutyPassJob.ID);
        assertNull(pass.cron(), "Spring's disabled cron is no schedule");
        assertNull(pass.nextRunAt());
        assertEquals("Only when an editor presses Run now on the Jobs page.", pass.when());
        assertFalse(pass.scheduled());
        Step off = step(RbiImportJob.ID);
        assertNull(off.nextRunAt());
        assertEquals("Its schedule is off on this server, so only when an editor presses Run now (otherwise every day at 01:30 IST).",
                off.when());
    }

    @Test
    void everyJobIsOfKindJob() {
        for (String id : List.of(RssIngestJob.ID, RbiImportJob.ID, AiSimplifyJob.ID, AiDutyPassJob.ID, "extra-job"))
            assertEquals(Kind.JOB, step(id).kind(), id);
    }

    @Test
    void liveCronDropsDisabledAndUnreadableCrons() {
        assertNull(HowItWorksService.liveCron(Scheduled.CRON_DISABLED));
        assertNull(HowItWorksService.liveCron(" - "));
        assertNull(HowItWorksService.liveCron("every day"));
        assertNull(HowItWorksService.liveCron(""));
        assertNull(HowItWorksService.liveCron(null));
        assertEquals("0 0 5 * * *", HowItWorksService.liveCron("0 0 5 * * *"));
    }

    @Test
    void listsKnownLimits() {
        HowItWorks h = service().describe();
        assertFalse(h.limits().isEmpty());
        assertTrue(h.limits().stream().anyMatch(l -> l.contains("not checked until an editor reviews them")));
        assertTrue(h.limits().stream().anyMatch(l -> l.contains("stays undated")));
    }

    private Step step(String id) {
        return service().steps().stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow();
    }
}
