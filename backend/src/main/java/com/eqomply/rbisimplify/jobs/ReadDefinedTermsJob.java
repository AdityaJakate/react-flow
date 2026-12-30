package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.carveout.CarveOuts;
import com.eqomply.rbisimplify.definition.DefinedTerms;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;

import static com.eqomply.rbisimplify.jobs.ServiceResults.*;

/**
 * Reads every document's defined terms ({@link DefinedTerms}) and RBI's carve-outs ({@link CarveOuts}) again, and
 * links duties to the terms they use. Runs every day and by hand (option documents: document codes). The same happens
 * after each AI reading and when RBI's text changes; the daily run catches anything those missed.
 */
@Component
@Order(14)
public class ReadDefinedTermsJob implements ScheduledJob {
    public static final String ID = "read-defined-terms";
    public static final String CRON = "${app.terms.cron:0 15 3 * * *}";

    private final DefinedTerms terms;
    private final CarveOuts carveOuts;
    private final String cron;

    public ReadDefinedTermsJob(DefinedTerms terms, CarveOuts carveOuts, @Value(CRON) String cron) {
        this.terms = terms; this.carveOuts = carveOuts; this.cron = cron;
    }

    @Override public String id() { return ID; }
    @Override public String name() { return "Read defined terms and carve-outs"; }
    @Override public String description() {
        return "Reads the terms each document defines and the sentences that narrow who part of it covers. Duties are linked to the terms "
                + "they use; a duty using a definition whose words changed goes back to check. A carve-out is proposed to editors, and "
                + "changes who a duty covers only once an editor confirms it.";
    }
    @Override public List<String> inputs() {
        return List.of("Each document's stored paragraphs and footnotes", "Live duties' quotes and plain lines", "Entity types and older class names");
    }
    @Override public List<String> outputs() {
        return List.of("Defined terms and which duties use them", "Duties sent back to check with a review row when a definition changed",
                "Carve-outs waiting for an editor");
    }
    @Override public String cron() { return cron; }
    @Override public boolean scheduled() { return !org.springframework.scheduling.annotation.Scheduled.CRON_DISABLED.equals(cron); }

    @Override public Map<String, String> checkOptions(Map<String, String> options) {
        Map<String, String> out = new LinkedHashMap<>();
        for (var e : options.entrySet()) {
            if (!ApplyAmendmentsJob.DOCUMENTS.equals(e.getKey()))
                throw new IllegalArgumentException("The job " + ID + " takes the option documents, not " + e.getKey() + ".");
            List<String> codes = ApplyAmendmentsJob.codes(e.getValue() == null ? "" : e.getValue());
            if (codes.isEmpty()) throw new IllegalArgumentException("documents names at least one document code.");
            out.put(ApplyAmendmentsJob.DOCUMENTS, String.join(",", codes));
        }
        return out;
    }

    @Override public JobResult run() { return run(Map.of()); }

    @Override public JobResult run(Map<String, String> options) {
        List<String> codes = ApplyAmendmentsJob.codes(options.getOrDefault(ApplyAmendmentsJob.DOCUMENTS, ""));
        DefinedTerms.Report t = terms.refreshAll(codes);
        CarveOuts.Report c = carveOuts.scanAll(codes);
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("terms", t.terms()); raw.put("termsAdded", t.added()); raw.put("termsChanged", t.changed()); raw.put("termsRemoved", t.removed());
        raw.put("dutyTermLinks", t.links()); raw.put("dutiesReopened", t.reopened());
        raw.put("carveOutSentences", c.sentences()); raw.put("carveOutDuties", c.duties()); raw.put("carveOutsProposed", c.proposed());
        raw.put("carveOutsWithdrawn", c.withdrawn());
        String summary = quantity(t.terms(), "defined term", "defined terms") + " (" + t.changed() + " changed); "
                + quantity(t.reopened(), "duty", "duties") + " sent back to check; "
                + quantity(c.proposed(), "carve-out", "carve-outs") + " proposed, " + c.withdrawn() + " withdrawn.";
        return JobResult.succeeded(summary, raw);
    }
}
