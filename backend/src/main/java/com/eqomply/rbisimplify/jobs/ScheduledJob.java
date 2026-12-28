package com.eqomply.rbisimplify.jobs;

import java.util.List;
import java.util.Map;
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

    /** What a run reads, in plain words, for the admin's How it works page. */
    default List<String> inputs() { return List.of(); }

    /** What a run writes or changes, in plain words, for the admin's How it works page. */
    default List<String> outputs() { return List.of(); }

    /** True when a run spends money, such as AI provider credits. */
    default boolean costsCredits() { return false; }

    /** Does the work on the calling thread. May throw; the runner records the exception as a failed run. */
    JobResult run();

    /**
     * Checks the options of a run by hand (query parameters of Run now, such as shadow=true) before it starts, and
     * returns them as the run will read them. Throws IllegalArgumentException, a 400, for one the job doesn't take. By
     * default a job takes none.
     */
    default Map<String, String> checkOptions(Map<String, String> options) {
        if (options != null && !options.isEmpty()) {
            throw new IllegalArgumentException("The job " + id() + " takes no options, but was given " + String.join(", ", options.keySet()) + ".");
        }
        return Map.of();
    }

    /** {@link #run()} with options that {@link #checkOptions} accepted. By default the same as {@link #run()}. */
    default JobResult run(Map<String, String> options) { return run(); }
}
