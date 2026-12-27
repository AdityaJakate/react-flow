package com.eqomply.rbisimplify.jobs;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Helpers for reading the result maps the services return, shared by the job adapters. */
final class ServiceResults {
    private ServiceResults() {}

    /**
     * The outcome every service result shares: "skipped" when the service's own guard found a run going, "error"
     * when the run stopped. Empty when the adapter should read the rest itself.
     */
    static Optional<JobResult> skippedOrFailed(Map<String, Object> raw) {
        // The service's own words are for logs; the page explains a busy skip itself.
        if (raw.get("skipped") != null) return Optional.of(JobResult.skipped(null, raw));
        if (raw.get("error") != null) return Optional.of(JobResult.failed(String.valueOf(raw.get("error")), null, raw));
        return Optional.empty();
    }

    /** A nested map of the result, or an empty one. */
    static Map<?, ?> section(Map<String, Object> raw, String key) {
        return raw.get(key) instanceof Map<?, ?> m ? m : Map.of();
    }

    static long number(Map<?, ?> map, String key) {
        return map.get(key) instanceof Number n ? n.longValue() : 0;
    }

    static Optional<String> text(Map<?, ?> map, String key) {
        return Optional.ofNullable(map.get(key)).map(String::valueOf);
    }

    /** "No new items", "1 new item", "3 new items". */
    static String count(long n, String noun) {
        return n == 0 ? "No " + noun + "s" : n == 1 ? "1 " + noun : grouped(n) + " " + noun + "s";
    }

    /** "0 duties", "1 duty", "1,234 duties": a figure inside a sentence, where "No" would read oddly. */
    static String quantity(long n, String one, String many) {
        return (n == 1 ? "1 " + one : grouped(n) + " " + many);
    }

    /** 12345 as "12,345". */
    static String grouped(long n) { return String.format(Locale.ENGLISH, "%,d", n); }
}
