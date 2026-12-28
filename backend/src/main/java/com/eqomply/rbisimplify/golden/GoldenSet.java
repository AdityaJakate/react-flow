package com.eqomply.rbisimplify.golden;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * The hand-checked ("golden") set: every {@code golden/<document code>.json} on the class path except
 * {@code baseline.json}. Each file is checked as it loads; a file that breaks the format stops the load with its name
 * and what is wrong, so a bad file never scores quietly.
 */
@Component
public class GoldenSet {
    static final String LOCATION = "classpath*:golden/*.json";
    public static final String BASELINE = "baseline.json";

    private static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    /** Reads the files now, so a file changed on disk in development is picked up by the next score. */
    public List<GoldenFile> files() {
        try {
            Resource[] found = new PathMatchingResourcePatternResolver().getResources(LOCATION);
            List<GoldenFile> out = new ArrayList<>();
            for (Resource r : found) {
                String name = Objects.toString(r.getFilename(), "");
                if (name.equals(BASELINE)) continue;
                try (InputStream in = r.getInputStream()) {
                    out.add(read(name, in));
                }
            }
            out.sort(Comparator.comparing(GoldenFile::document));
            Set<String> seen = new HashSet<>();
            for (GoldenFile f : out) {
                if (!seen.add(f.document())) throw new IllegalStateException("Two hand-check files are for " + f.document() + ".");
            }
            return List.copyOf(out);
        } catch (IOException e) {
            throw new IllegalStateException("The hand-check files couldn't be read: " + e.getMessage(), e);
        }
    }

    /** One file, checked: its document code matches its name, and every duty has an id, a paragraph and a sentence. */
    static GoldenFile read(String name, InputStream in) throws IOException {
        GoldenFile f;
        try {
            f = JSON.readValue(in, GoldenFile.class);
        } catch (IOException e) {
            throw new IllegalStateException("Hand-check file " + name + " is not valid: " + e.getMessage(), e);
        }
        List<String> problems = problems(name, f);
        if (!problems.isEmpty()) throw new IllegalStateException("Hand-check file " + name + ": " + String.join("; ", problems));
        return f;
    }

    static List<String> problems(String name, GoldenFile f) {
        List<String> p = new ArrayList<>();
        if (f.document() == null || f.document().isBlank()) { p.add("no document code"); return p; }
        if (!name.isEmpty() && !name.equals(f.document() + ".json")) p.add("is for " + f.document() + " but is named " + name);
        if (f.labelledBy() == null || f.labelledBy().isBlank()) p.add("doesn't say who labelled it (labelledBy)");
        Set<String> ids = new HashSet<>();
        int n = 0;
        for (GoldenFile.GoldDuty d : f.duties()) {
            n++;
            String which = d == null || d.id() == null ? "duty " + n : d.id();
            if (d == null) { p.add(which + " is empty"); continue; }
            if (d.id() == null || d.id().isBlank()) p.add(which + " has no id");
            else if (!ids.add(d.id())) p.add(which + " is used twice");
            if (d.para() == null || d.para().isBlank()) p.add(which + " has no paragraph");
            if (d.sentence() == null || d.sentence().isBlank()) p.add(which + " has no sentence");
        }
        for (GoldenFile.NotDuty d : f.notDuties()) {
            if (d == null || d.sentence() == null || d.sentence().isBlank()) p.add("a not-duty has no sentence");
        }
        return p;
    }
}
