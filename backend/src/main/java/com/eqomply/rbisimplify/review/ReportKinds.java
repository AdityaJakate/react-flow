package com.eqomply.rbisimplify.review;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The types a reader picks for a report and the statuses an editor gives it, with the words both see. */
public final class ReportKinds {
    private ReportKinds() {}

    public static final String DATE_OR_DEADLINE = "date_or_deadline", WHO_IT_COVERS = "who_it_covers",
            MEANING_CHANGED = "meaning_changed", MISSING_DUTY = "missing_duty", OTHER = "other";
    public static final String RECEIVED = "received", BEING_CHECKED = "being_checked", FIXED = "fixed", NO_CHANGE = "no_change";

    public static final Map<String, String> TYPES = ordered(DATE_OR_DEADLINE, "A date or deadline is wrong", WHO_IT_COVERS,
            "Who it covers is wrong", MEANING_CHANGED, "The meaning changed", MISSING_DUTY, "A duty is missing", OTHER, "Something else");
    public static final Map<String, String> STATUSES = ordered(RECEIVED, "Received", BEING_CHECKED, "Being checked", FIXED, "Fixed",
            NO_CHANGE, "Checked, no change");

    public static final List<String> OPEN = List.of(RECEIVED, BEING_CHECKED);
    public static final List<String> CLOSED = List.of(FIXED, NO_CHANGE);

    /** The list filters: new (open), done (closed), all, or one status. */
    public static final String NEW = "new", DONE = "done", ALL = "all";
    private static final Set<String> FILTERS = Set.of(NEW, DONE, ALL);

    public static boolean closed(String status) { return CLOSED.contains(status); }

    /** @throws IllegalArgumentException for an unknown type */
    public static String type(String type) {
        if (type == null || type.isBlank()) return OTHER;
        if (TYPES.containsKey(type)) return type;
        throw new IllegalArgumentException("type must be one of " + String.join(", ", TYPES.keySet()) + ".");
    }

    /** A status as an editor sets it; the older new and done still work (received, no_change). */
    public static String status(String status) {
        if (NEW.equals(status)) return RECEIVED;
        if (DONE.equals(status)) return NO_CHANGE;
        if (status != null && STATUSES.containsKey(status)) return status;
        throw new IllegalArgumentException("status must be one of " + String.join(", ", STATUSES.keySet()) + ".");
    }

    /** The statuses a list filter shows. */
    public static List<String> filter(String filter) {
        if (NEW.equals(filter)) return OPEN;
        if (DONE.equals(filter)) return CLOSED;
        if (ALL.equals(filter)) return List.copyOf(STATUSES.keySet());
        if (filter != null && STATUSES.containsKey(filter)) return List.of(filter);
        throw new IllegalArgumentException("status must be new, done, all or one of " + String.join(", ", STATUSES.keySet()) + ".");
    }

    private static Map<String, String> ordered(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return java.util.Collections.unmodifiableMap(m);
    }

    static boolean knownFilter(String f) { return FILTERS.contains(f) || STATUSES.containsKey(f); }
}
