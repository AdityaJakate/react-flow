package com.eqomply.rbisimplify.jobs;

import java.util.Optional;

/** One piece of background work that runs on a cron schedule and can also be run by hand from the admin area. */
public interface ScheduledJob {
    /** Stable id used in URLs, for example rss-ingest. */
    String id();

    String name();

    /** One or two plain sentences on what a run does. */
    String description();

    /** Spring cron expression, read in Asia/Kolkata time. */
    String cron();

    /** True when the schedule is on. Runs by hand work either way. */
    boolean scheduled();

    /** Why the job can't run on this server, for example a missing API key. Empty when it can. */
    default Optional<String> unavailableReason() { return Optional.empty(); }

    /** True when a run spends money, such as AI provider credits. */
    default boolean costsCredits() { return false; }

    /** Does the work on the calling thread. May throw; the runner records the exception as a failed run. */
    JobResult run();
}
