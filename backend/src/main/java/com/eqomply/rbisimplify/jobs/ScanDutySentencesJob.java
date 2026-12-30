package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.review.DutySentences;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.*;

import static com.eqomply.rbisimplify.jobs.ServiceResults.*;

/**
 * Finds the duty sentences of every document (or the named ones) and which of them no duty covers: the possible
 * missed duties ({@link DutySentences}). No schedule and no AI; it also runs for each document after its AI reading.
 */
@Component
@Order(8)
public class ScanDutySentencesJob implements ScheduledJob {
    public static final String ID = "scan-duty-sentences";
    public static final String DOCUMENTS = "documents";

    private final DutySentences service;

    public ScanDutySentencesJob(DutySentences service) { this.service = service; }

    @Override public String id() { return ID; }
    @Override public String name() { return "Find duty sentences no duty covers"; }
    @Override public String description() {
        return "Reads every sentence of RBI's text with \"shall\", \"should\", \"must\" and the like, and checks that a duty covers it. "
                + "A sentence no duty covers is a possible missed duty, and its document is extraction incomplete until an editor settles it.";
    }
    @Override public List<String> inputs() {
        return List.of("RBI's stored text of each document, or its duties' stored quotes", "Live duties and where their quotes are placed");
    }
    @Override public List<String> outputs() {
        return List.of("Each duty sentence and what settles it: covered, added, no duty, or open", "Documents marked extraction incomplete");
    }
    @Override public String cron() { return Scheduled.CRON_DISABLED; }
    @Override public boolean scheduled() { return false; }

    @Override public Map<String, String> checkOptions(Map<String, String> options) {
        Map<String, String> out = new LinkedHashMap<>();
        for (var e : options.entrySet()) {
            if (!DOCUMENTS.equals(e.getKey()))
                throw new IllegalArgumentException("The job " + ID + " takes the option documents, not " + e.getKey() + ".");
            List<String> codes = codes(e.getValue() == null ? "" : e.getValue());
            if (codes.isEmpty()) throw new IllegalArgumentException("documents names at least one document code.");
            out.put(DOCUMENTS, String.join(",", codes));
        }
        return out;
    }

    @Override public JobResult run() { return run(Map.of()); }

    @Override public JobResult run(Map<String, String> options) {
        DutySentences.Report r = service.scanAll(codes(options.getOrDefault(DOCUMENTS, "")));
        if (r == null) return JobResult.skipped(null, Map.of("skipped", "a scan is already going"));
        return toResult(r);
    }

    private static List<String> codes(String list) {
        return Arrays.stream(list.split(",")).map(String::strip).filter(c -> !c.isEmpty()).distinct().toList();
    }

    /** "1,204 duty sentences in 310 documents: 812 covered, 9 added, 40 not the entity's, 3 no duty, 340 open. 96 documents incomplete." */
    static JobResult toResult(DutySentences.Report r) {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("ranAt", r.ranAt().toString());
        raw.put("documents", r.documents());
        raw.put("documentsWithSentences", r.documentsWithSentences());
        raw.put("documentsIncomplete", r.documentsIncomplete());
        raw.put("sentences", r.totals().sentences());
        raw.put("open", r.totals().open());
        raw.put("covered", r.totals().covered());
        raw.put("added", r.totals().added());
        raw.put("notEntity", r.totals().notEntity());
        raw.put("noDuty", r.totals().noDuty());
        if (!r.notFound().isEmpty()) raw.put("notFound", r.notFound());
        String summary = quantity(r.totals().sentences(), "duty sentence", "duty sentences") + " in "
                + quantity(r.documentsWithSentences(), "document", "documents") + ": " + grouped(r.totals().covered()) + " covered, "
                + grouped(r.totals().added()) + " added, " + grouped(r.totals().notEntity()) + " not the entity's, "
                + grouped(r.totals().noDuty()) + " no duty, " + grouped(r.totals().open()) + " open. "
                + quantity(r.documentsIncomplete(), "document is", "documents are") + " extraction incomplete.";
        return JobResult.succeeded(summary, raw);
    }
}
