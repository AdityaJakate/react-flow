package com.eqomply.rbisimplify.crosswalk;

import java.util.Arrays;

/** Where a crosswalk row came from, as stored in circular_crosswalk.source, with the words the page shows for it. */
public enum CrosswalkSource {
    MD_ANNEX("md_annex", "RBI text"),
    WITHDRAWN_LIST("withdrawn_list", "On RBI's list of withdrawn circulars"),
    EDITOR("editor", "Our mapping");

    private final String dbValue;
    private final String label;

    CrosswalkSource(String dbValue, String label) { this.dbValue = dbValue; this.label = label; }

    public String dbValue() { return dbValue; }

    public String label() { return label; }

    public static CrosswalkSource fromDb(String value) {
        return Arrays.stream(values()).filter(s -> s.dbValue.equals(value)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown crosswalk source: " + value));
    }
}
