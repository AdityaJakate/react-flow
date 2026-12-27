package com.eqomply.rbisimplify.jobs;

import java.util.Optional;
import java.util.function.Supplier;

/** A job whose run, schedule and availability each test sets. */
class FakeJob implements ScheduledJob {
    final String id;
    boolean scheduled = true;
    String unavailable;
    Supplier<JobResult> work = () -> JobResult.succeeded("Done", null);
    int runs;

    FakeJob(String id) { this.id = id; }

    @Override public String id() { return id; }
    @Override public String name() { return "Fake " + id; }
    @Override public String description() { return "A job for tests."; }
    @Override public String cron() { return "0 0 */6 * * *"; }
    @Override public boolean scheduled() { return scheduled; }
    @Override public Optional<String> unavailableReason() { return Optional.ofNullable(unavailable); }
    @Override public JobResult run() { runs++; return work.get(); }
}
