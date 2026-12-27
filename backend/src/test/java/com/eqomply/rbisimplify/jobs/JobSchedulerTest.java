package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.scheduling.TaskScheduler;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class JobSchedulerTest {
    private static final Instant NOW = Instant.parse("2026-12-26T04:00:00Z");

    private final JobRunner runner = mock(JobRunner.class);
    private final TaskScheduler tasks = mock(TaskScheduler.class);
    private final JobScheduler scheduler = new JobScheduler(runner, tasks, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void scheduledRunsWaitOnTheSchedulerThread() {
        when(runner.runsOnSchedule(RssIngestJob.ID)).thenReturn(true);
        scheduler.rssIngest();
        verify(runner).runAndWait(RssIngestJob.ID, Trigger.SCHEDULE, null);
        verify(runner, never()).start(any(), any(), any());
    }

    @Test
    void doesNotFireAJobThatIsOffOrCantRunHere() {
        scheduler.aiSimplify();
        scheduler.rbiImport();
        verify(runner, never()).runAndWait(any(), any(), any());
    }

    @Test
    void firstImportRunsInTheBackgroundAMinuteAfterStart() {
        scheduler.firstImport();
        verifyNoInteractions(tasks);

        when(runner.runsOnSchedule(RbiImportJob.ID)).thenReturn(true);
        scheduler.firstImport();
        ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
        verify(tasks).schedule(task.capture(), eq(NOW.plus(JobScheduler.FIRST_IMPORT_DELAY)));

        task.getValue().run();
        verify(runner).start(RbiImportJob.ID, Trigger.STARTUP, null);
    }
}
