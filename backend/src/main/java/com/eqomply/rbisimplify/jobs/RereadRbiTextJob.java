package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.ingest.rbi.RbiImportService;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.eqomply.rbisimplify.jobs.ServiceResults.*;

/** Reads RBI's page again for named documents whose text came from RBI: what changed becomes a new version. By hand only. */
@Component
@Order(12)
public class RereadRbiTextJob implements ScheduledJob {
    public static final String ID = "reread-rbi-text";

    private final RbiImportService service;

    public RereadRbiTextJob(RbiImportService service) { this.service = service; }

    @Override public String id() { return ID; }
    @Override public String name() { return "Read RBI's page again"; }
    @Override public String description() {
        return "Reads RBI's page again for the documents named (option documents). A paragraph whose words changed gets a new version, "
                + "and its duties are placed again or sent back to check; RBI's earlier text is kept.";
    }
    @Override public List<String> inputs() { return List.of("RBI's page of each document named", "Its stored paragraph versions"); }
    @Override public List<String> outputs() {
        return List.of("New paragraph versions where the words changed", "Duties placed again, or sent back to check with a review row");
    }
    @Override public String cron() { return Scheduled.CRON_DISABLED; }
    @Override public boolean scheduled() { return false; }

    @Override public Map<String, String> checkOptions(Map<String, String> options) {
        Map<String, String> out = new LinkedHashMap<>();
        for (var e : options.entrySet()) {
            if (!ApplyAmendmentsJob.DOCUMENTS.equals(e.getKey()))
                throw new IllegalArgumentException("The job " + ID + " takes the option documents, not " + e.getKey() + ".");
            List<String> codes = ApplyAmendmentsJob.codes(e.getValue() == null ? "" : e.getValue());
            if (codes.isEmpty()) throw new IllegalArgumentException("documents names at least one document code.");
            if (codes.size() > 50) throw new IllegalArgumentException("Read at most 50 documents again at once.");
            out.put(ApplyAmendmentsJob.DOCUMENTS, String.join(",", codes));
        }
        if (out.isEmpty()) throw new IllegalArgumentException("Name the documents to read again: documents=md-1,md-2.");
        return out;
    }

    @Override public JobResult run() {
        return JobResult.failed("Name the documents to read again: documents=md-1,md-2.");
    }

    @Override public JobResult run(Map<String, String> options) {
        List<String> codes = ApplyAmendmentsJob.codes(options.getOrDefault(ApplyAmendmentsJob.DOCUMENTS, ""));
        if (codes.isEmpty()) return run();
        Map<String, Object> raw;
        try {
            raw = service.reread(codes);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return JobResult.failed("Stopped.");
        }
        String summary = "Read " + number(raw, "read") + " of " + quantity(number(raw, "documents"), "document", "documents") + " again: "
                + quantity(number(raw, "paragraphsChanged"), "paragraph", "paragraphs") + " changed, " + number(raw, "paragraphsAdded") + " added.";
        return number(raw, "failed") > 0 ? JobResult.failed(number(raw, "failed") + " could not be read.", summary, raw)
                : JobResult.succeeded(summary, raw);
    }
}
