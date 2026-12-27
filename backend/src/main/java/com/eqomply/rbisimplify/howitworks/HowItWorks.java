package com.eqomply.rbisimplify.howitworks;

import com.eqomply.rbisimplify.jobs.JobRun;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonValue;

import java.time.Instant;
import java.util.List;

/** The body of GET /api/admin/how-it-works: the flow, the parsing rules and what the app can't do. */
public record HowItWorks(List<Step> steps, List<Parser> parsers, List<String> limits) {

    /**
     * One step of the flow, in pipeline order. jobId is set for a scheduled job (Admin, Scheduled jobs); cron,
     * nextRunAt and lastRun are null where the step has none. nextRunAt is set only when the schedule will fire it.
     * lastRun is the last finished run since the server started. kind says who or what runs the step.
     */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Step(String id, String name, Kind kind, String what, String when, String cron, boolean scheduled, boolean available,
                       String unavailableReason, Instant nextRunAt, JobRun lastRun, String jobId, List<String> inputs,
                       List<String> outputs) {}

    /** Who or what runs a step, sent as "job", "timer", "person" or "readers". */
    public enum Kind {
        /** A scheduled job, on Admin, Scheduled jobs. */
        JOB,
        /** Runs by itself on a timer or at start-up, but is not on the Jobs page: the backfills and the weekly email. */
        TIMER,
        /** An editor does it: review, publishing. */
        PERSON,
        /** What readers do on the site. */
        READERS;

        @JsonValue
        public String json() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    /** A parser or rule component, as it describes itself next to its code. */
    public record Parser(String id, String name, String usedBy, List<String> rules, List<String> limits) {
        static Parser of(HowItWorksPart part) {
            return new Parser(part.id(), part.name(), part.usedBy(), part.rules(), part.limits());
        }
    }
}
