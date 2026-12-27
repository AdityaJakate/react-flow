package com.eqomply.rbisimplify.jobs;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * How one run ended. summary is one line for the admin page; details keeps the service's own result for callers
 * that still answer with it, such as the inbox refresh.
 */
public record JobResult(Outcome outcome, String summary, String error, Map<String, Object> details) {
    public enum Outcome { SUCCEEDED, FAILED, SKIPPED }

    public JobResult {
        details = details == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(details));
    }

    public static JobResult succeeded(String summary, Map<String, Object> details) {
        return new JobResult(Outcome.SUCCEEDED, summary, null, details);
    }

    public static JobResult skipped(String summary, Map<String, Object> details) {
        return new JobResult(Outcome.SKIPPED, summary, null, details);
    }

    public static JobResult failed(String error, String summary, Map<String, Object> details) {
        return new JobResult(Outcome.FAILED, summary, error, details);
    }

    public static JobResult failed(String error) { return failed(error, null, null); }
}
