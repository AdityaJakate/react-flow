package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.common.ConflictException;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.jobs.JobResult.Outcome;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.RejectedExecutionException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JobRunnerTest {
    private static final Instant NOW = Instant.parse("2026-12-26T04:00:00Z");

    private final AuditLogRepository audit = mock(AuditLogRepository.class);
    private final FakeJob job = new FakeJob("fake");
    /** Holds started runs until the test lets them go, so a run can be "going" for as long as a test needs. */
    private final List<Runnable> held = new ArrayList<>();

    private JobRunner runner(JobRunner.Launcher launcher) {
        return new JobRunner(List.of(job), audit, launcher, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private JobRunner holding() { return runner((id, work) -> held.add(work)); }

    private JobRunner direct() { return runner((id, work) -> work.run()); }

    @Test
    void secondRunByHandIsRefusedWhileTheFirstIsGoing() {
        JobRunner r = holding();
        JobView first = r.start("fake", Trigger.MANUAL, "asha");
        assertTrue(first.running());
        assertEquals(Trigger.MANUAL, first.currentRun().trigger());

        ConflictException e = assertThrows(ConflictException.class, () -> r.start("fake", Trigger.MANUAL, "ravi"));
        assertEquals("It's already running.", e.getMessage());

        held.forEach(Runnable::run);
        assertEquals(1, job.runs);
        assertFalse(r.view("fake").running());
        assertDoesNotThrow(() -> r.start("fake", Trigger.MANUAL, "ravi"));
    }

    @Test
    void scheduledRunWhileBusyIsRecordedAsSkipped() {
        JobRunner r = holding();
        r.start("fake", Trigger.MANUAL, "asha");

        JobView v = assertDoesNotThrow(() -> r.start("fake", Trigger.SCHEDULE, null));

        assertTrue(v.running());
        JobRun skipped = v.runs().get(0);
        assertEquals(Outcome.SKIPPED, skipped.outcome());
        assertEquals(Trigger.SCHEDULE, skipped.trigger());
        assertNull(skipped.summary());
        assertEquals(1, held.size(), "the skipped run must not start the job");
    }

    @Test
    void failureIsRecordedAndTheGuardReleased() {
        job.work = () -> { throw new IllegalStateException("RBI's site said no"); };
        JobRunner r = direct();

        JobView v = r.start("fake", Trigger.MANUAL, "asha");

        assertFalse(v.running());
        JobRun run = v.runs().get(0);
        assertEquals(Outcome.FAILED, run.outcome());
        assertEquals("RBI's site said no", run.error());
        assertEquals(NOW, run.finishedAt());
        assertDoesNotThrow(() -> r.start("fake", Trigger.MANUAL, "asha"));
    }

    @Test
    void keepsTheTenNewestRunsNewestFirst() {
        int[] n = {0};
        job.work = () -> JobResult.succeeded("run " + (++n[0]), null);
        JobRunner r = direct();

        for (int i = 0; i < 12; i++) r.start("fake", Trigger.SCHEDULE, null);

        List<JobRun> runs = r.view("fake").runs();
        assertEquals(JobRunner.HISTORY_SIZE, runs.size());
        assertEquals("run 12", runs.get(0).summary());
        assertEquals("run 3", runs.get(9).summary());
    }

    @Test
    void runByHandIsAuditedAndScheduledRunsAreNot() {
        JobRunner r = direct();
        r.start("fake", Trigger.SCHEDULE, null);
        verifyNoInteractions(audit);

        r.start("fake", Trigger.MANUAL, "asha");

        ArgumentCaptor<AuditLog> row = ArgumentCaptor.forClass(AuditLog.class);
        verify(audit).save(row.capture());
        assertEquals("asha", row.getValue().actor);
        assertEquals("RUN_JOB", row.getValue().action);
        assertEquals("job", row.getValue().entity);
        assertEquals("fake", row.getValue().entityId);
        assertEquals("asha", r.view("fake").runs().get(0).triggeredBy());
    }

    @Test
    void failedAuditLeavesTheJobFreeToRun() {
        when(audit.save(any())).thenThrow(new IllegalStateException("database is down"));
        JobRunner r = direct();

        assertThrows(IllegalStateException.class, () -> r.start("fake", Trigger.MANUAL, "asha"));

        assertEquals(0, job.runs);
        assertFalse(r.view("fake").running());
    }

    @Test
    void jobThatCantRunHereIsRefusedByHandAndLeavesNoRunOnSchedule() {
        job.unavailable = "No API key is set.";
        JobRunner r = direct();

        ConflictException e = assertThrows(ConflictException.class, () -> r.start("fake", Trigger.MANUAL, "asha"));
        assertEquals("No API key is set.", e.getMessage());

        assertFalse(r.runsOnSchedule("fake"));
        JobResult skipped = r.runAndWait("fake", Trigger.SCHEDULE, null);
        assertEquals(Outcome.SKIPPED, skipped.outcome());
        assertTrue(r.view("fake").runs().isEmpty(), "a job that can't run here has no runs to show");
        assertNull(r.view("fake").nextRunAt(), "no next run while it can't run here");
        assertEquals(0, job.runs);
        verifyNoInteractions(audit);
    }

    @Test
    void errorIsRecordedWithItsCauseThenPassedOn() {
        job.work = () -> { throw new OutOfMemoryError("Java heap space"); };
        JobRunner r = direct();

        assertThrows(OutOfMemoryError.class, () -> r.runAndWait("fake", Trigger.SCHEDULE, null));

        JobView v = r.view("fake");
        assertFalse(v.running());
        assertEquals(Outcome.FAILED, v.runs().get(0).outcome());
        assertEquals("Java heap space", v.runs().get(0).error());
    }

    @Test
    void runThatCantBeStartedIsRecordedAsFailedAndFreesTheJob() {
        JobRunner r = runner((id, work) -> { throw new RejectedExecutionException("no threads left"); });

        JobView v = r.start("fake", Trigger.MANUAL, "asha");

        assertFalse(v.running());
        assertNull(v.currentRun());
        assertEquals(Outcome.FAILED, v.runs().get(0).outcome());
        assertEquals("The run couldn't be started: no threads left", v.runs().get(0).error());
        assertEquals(0, job.runs);
        assertTrue(r.runsOnSchedule("fake"));
    }

    @Test
    void launchesWithTheJobId() {
        List<String> launched = new ArrayList<>();
        runner((id, work) -> launched.add(id)).start("fake", Trigger.MANUAL, "asha");
        assertEquals(List.of("fake"), launched);
    }

    @Test
    void runningRunIsCurrentAndNotYetInHistory() {
        JobRunner r = holding();
        r.start("fake", Trigger.MANUAL, "asha");

        JobView going = r.view("fake");
        assertTrue(going.running());
        assertNotNull(going.currentRun());
        assertTrue(going.runs().isEmpty());

        held.forEach(Runnable::run);
        JobView done = r.view("fake");
        assertFalse(done.running());
        assertNull(done.currentRun());
        assertEquals(1, done.runs().size());
    }

    @Test
    void twoJobsWithOneIdFailAtStartup() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> new JobRunner(List.of(job, new FakeJob("fake")), audit, (id, work) -> work.run(), Clock.systemUTC()));
        assertEquals("Two jobs have the id fake", e.getMessage());
    }

    @Test
    void runAndWaitReturnsTheServiceDetails() {
        job.work = () -> JobResult.succeeded("2 new items", Map.of("RBI notifications", 2));
        JobResult result = direct().runAndWait("fake", Trigger.MANUAL, "asha");
        assertEquals(Map.of("RBI notifications", 2), result.details());
    }

    @Test
    void unknownJobIsNotFound() {
        assertThrows(NotFoundException.class, () -> direct().start("nope", Trigger.MANUAL, "asha"));
    }

    @Test
    void nextRunShowsOnlyWhenTheScheduleIsOn() {
        JobRunner r = direct();
        // 04:00 UTC is 09:30 IST; "every 6 hours" next fires at 12:00 IST, 06:30 UTC.
        assertEquals(Instant.parse("2026-12-26T06:30:00Z"), r.view("fake").nextRunAt());
        job.scheduled = false;
        assertNull(r.view("fake").nextRunAt());
        assertFalse(JobsView.of(r.views()).scheduledRunsOn());
    }
}
