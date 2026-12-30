package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.common.ConflictException;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The one way every job runs, whether on its schedule, at startup or by hand, so all paths share one guard against
 * running twice at once and one history. History is kept in memory since the server started, on purpose.
 */
@Component
public class JobRunner {
    private static final Logger log = LoggerFactory.getLogger(JobRunner.class);
    static final int HISTORY_SIZE = 10;
    static final String ALREADY_RUNNING = "It's already running.";

    /** Starts a job's work off the caller's thread. A separate type so tests can hold or refuse a start. */
    @FunctionalInterface
    interface Launcher {
        void launch(String jobId, Runnable work);
    }

    private static final Launcher VIRTUAL_THREADS = (jobId, work) -> Thread.ofVirtual().name("job-" + jobId).start(work);

    private final Map<String, Slot> slots = new LinkedHashMap<>();
    private final AuditLogRepository audit;
    private final Launcher launcher;
    private final Clock clock;

    @Autowired
    public JobRunner(List<ScheduledJob> jobs, AuditLogRepository audit, Clock clock) {
        this(jobs, audit, VIRTUAL_THREADS, clock);
    }

    JobRunner(List<ScheduledJob> jobs, AuditLogRepository audit, Launcher launcher, Clock clock) {
        for (ScheduledJob job : jobs) {
            if (slots.putIfAbsent(job.id(), new Slot(job)) != null) {
                throw new IllegalStateException("Two jobs have the id " + job.id());
            }
        }
        this.audit = audit; this.launcher = launcher; this.clock = clock;
    }

    public List<JobView> views() { return slots.values().stream().map(this::view).toList(); }

    public JobView view(String id) { return view(slot(id)); }

    /** True when the job's schedule is on and it can run on this server. Only then does a schedule fire it. */
    public boolean runsOnSchedule(String id) {
        ScheduledJob job = slot(id).job;
        return job.scheduled() && job.unavailableReason().isEmpty();
    }

    /**
     * Starts a run in the background and returns the job as it stands. By hand, a job that is busy or can't run here
     * is refused with a {@link ConflictException}; otherwise a busy job's run is recorded as skipped.
     */
    public JobView start(String id, Trigger trigger, String user) {
        return start(id, trigger, user, Map.of());
    }

    /**
     * {@link #start} with options for this one run, such as shadow=true for the simplify job. Options the job doesn't
     * take are refused (IllegalArgumentException) before anything starts. The audit log records them.
     */
    public JobView start(String id, Trigger trigger, String user, Map<String, String> options) {
        Slot slot = slot(id);
        Map<String, String> checked = slot.job.checkOptions(options == null ? Map.of() : options);
        Claim claim = claim(slot, trigger, user, checked);
        if (claim.started()) dispatch(slot, claim.run(), checked);
        return view(slot);
    }

    /** Runs on the calling thread and returns how it ended, with the same guard and history as {@link #start}. */
    public JobResult runAndWait(String id, Trigger trigger, String user) {
        return runAndWait(id, trigger, user, Map.of());
    }

    /** {@link #runAndWait} with options, as {@link #start(String, Trigger, String, Map)}. */
    public JobResult runAndWait(String id, Trigger trigger, String user, Map<String, String> options) {
        Slot slot = slot(id);
        Map<String, String> checked = slot.job.checkOptions(options == null ? Map.of() : options);
        Claim claim = claim(slot, trigger, user, checked);
        return claim.started() ? execute(slot, claim.run(), checked) : claim.skipped();
    }

    private Slot slot(String id) {
        Slot slot = slots.get(id);
        if (slot == null) throw new NotFoundException("Job " + id);
        return slot;
    }

    private JobView view(Slot slot) {
        Snapshot s = slot.snapshot();
        return JobView.of(slot.job, s.running(), s.current(), s.runs(), clock.instant());
    }

    /** Either a run that holds the job's guard, or the skip that stands for it. */
    private record Claim(JobRun run, JobResult skipped) {
        static Claim started(JobRun run) { return new Claim(run, null); }
        static Claim skipped(JobResult skipped) { return new Claim(null, skipped); }
        boolean started() { return run != null; }
    }

    /** Takes the job's guard for a new run, or refuses or skips it. The single place these rules live. */
    private Claim claim(Slot slot, Trigger trigger, String user, Map<String, String> options) {
        boolean byHand = trigger == Trigger.MANUAL;
        Optional<String> unavailable = slot.job.unavailableReason();
        if (unavailable.isPresent()) {
            if (byHand) throw new ConflictException(unavailable.get());
            // Schedules don't fire a job that can't run here, so this is no run and leaves nothing in the history.
            return Claim.skipped(JobResult.skipped(unavailable.get(), null));
        }
        JobRun run = JobRun.started(trigger, user, clock.instant());
        if (!slot.claim(run)) {
            if (byHand) throw new ConflictException(ALREADY_RUNNING);
            // A skip because the job was busy carries no summary: the page says why in its own words.
            JobResult skipped = JobResult.skipped(null, null);
            slot.record(run.finished(clock.instant(), skipped));
            return Claim.skipped(skipped);
        }
        if (byHand) auditOrRelease(slot, user, options);
        return Claim.started(run);
    }

    private void auditOrRelease(Slot slot, String user, Map<String, String> options) {
        try {
            AuditLog row = new AuditLog();
            row.actor = user; row.action = "RUN_JOB"; row.entity = "job"; row.entityId = slot.job.id();
            if (!options.isEmpty()) {
                var detail = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
                options.forEach(detail::put);
                row.detail = detail;
            }
            audit.save(row);
        } catch (RuntimeException e) {
            slot.release();
            throw e;
        }
    }

    private void dispatch(Slot slot, JobRun run, Map<String, String> options) {
        try {
            launcher.launch(slot.job.id(), () -> execute(slot, run, options));
        } catch (RuntimeException e) {
            log.warn("Job {} couldn't be started", slot.job.id(), e);
            slot.finish(run.finished(clock.instant(), JobResult.failed("The run couldn't be started: " + message(e))));
        }
    }

    /** Runs the job and records how it ended. An Error is recorded with its cause, then passed on. */
    private JobResult execute(Slot slot, JobRun run, Map<String, String> options) {
        JobResult result = JobResult.failed("The run stopped without a result.");
        try {
            result = Objects.requireNonNullElse(options.isEmpty() ? slot.job.run() : slot.job.run(options), result);
        } catch (Throwable t) {
            log.warn("Job {} failed", slot.job.id(), t);
            result = JobResult.failed(message(t));
            if (t instanceof Error) throw t;
        } finally {
            slot.finish(run.finished(clock.instant(), result));
        }
        return result;
    }

    private static String message(Throwable t) { return Objects.requireNonNullElse(t.getMessage(), t.getClass().getSimpleName()); }

    /** What a reader sees of one job at one moment: never a run both current and in history. */
    private record Snapshot(boolean running, JobRun current, List<JobRun> runs) {}

    /** One job's guard, current run and bounded history, changed and read together under the slot's lock. */
    private static final class Slot {
        final ScheduledJob job;
        private final AtomicBoolean running = new AtomicBoolean();
        private JobRun current;
        private final Deque<JobRun> history = new ArrayDeque<>();

        Slot(ScheduledJob job) { this.job = job; }

        /** Takes the guard for this run. False when another run holds it. */
        synchronized boolean claim(JobRun run) {
            if (!running.compareAndSet(false, true)) return false;
            current = run;
            return true;
        }

        /** Moves the current run into history and frees the guard, in one step. */
        synchronized void finish(JobRun done) {
            record(done);
            release();
        }

        synchronized void record(JobRun run) {
            history.addFirst(run);
            while (history.size() > HISTORY_SIZE) history.removeLast();
        }

        synchronized void release() {
            current = null;
            running.set(false);
        }

        synchronized Snapshot snapshot() { return new Snapshot(running.get(), current, List.copyOf(history)); }
    }
}
