package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.versions.TextUpkeep;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;

import static com.eqomply.rbisimplify.jobs.ServiceResults.*;

/**
 * Applies amendments to their parent's text and keeps every document's paragraphs and duties to the text valid today
 * ({@link TextUpkeep}). Runs every day, after each RBI import run, and by hand (option documents: amendment codes).
 */
@Component
@Order(11)
public class ApplyAmendmentsJob implements ScheduledJob {
    public static final String ID = "apply-amendments";
    public static final String DOCUMENTS = "documents";
    public static final String CRON = "${app.amendments.cron:0 45 2 * * *}";

    private final TextUpkeep upkeep;
    private final String cron;

    public ApplyAmendmentsJob(TextUpkeep upkeep, @Value(CRON) String cron) { this.upkeep = upkeep; this.cron = cron; }

    @Override public String id() { return ID; }
    @Override public String name() { return "Apply amendments to RBI's text"; }
    @Override public String description() {
        return "Reads what each amendment changes in its parent document and writes it as new versions of the parent's paragraphs, "
                + "from the day it takes effect. An instruction that can't be matched changes nothing and is listed as failed. "
                + "Then brings paragraphs to today's text: duties are placed again on the new text, sent back to check, or retired with where they went.";
    }
    @Override public List<String> inputs() {
        return List.of("Amendments with stored text, and their parents' text as it stood on the day each takes effect",
                "Paragraph versions that started or ended lately", "Live duties of changed paragraphs and of successor documents");
    }
    @Override public List<String> outputs() {
        return List.of("New paragraph versions, never overwriting RBI's earlier text", "What each amendment operation did: applied, failed, waiting",
                "Duties placed again, sent back to check with a review row, or retired", "Where retired duties went");
    }
    @Override public String cron() { return cron; }
    @Override public boolean scheduled() { return !org.springframework.scheduling.annotation.Scheduled.CRON_DISABLED.equals(cron); }

    @Override public Map<String, String> checkOptions(Map<String, String> options) {
        Map<String, String> out = new LinkedHashMap<>();
        for (var e : options.entrySet()) {
            if (!DOCUMENTS.equals(e.getKey()))
                throw new IllegalArgumentException("The job " + ID + " takes the option documents, not " + e.getKey() + ".");
            List<String> codes = codes(e.getValue() == null ? "" : e.getValue());
            if (codes.isEmpty()) throw new IllegalArgumentException("documents names at least one amendment code.");
            out.put(DOCUMENTS, String.join(",", codes));
        }
        return out;
    }

    @Override public JobResult run() { return run(Map.of()); }

    @Override public JobResult run(Map<String, String> options) {
        List<String> codes = codes(options.getOrDefault(DOCUMENTS, ""));
        Map<String, Object> r = upkeep.run(codes.isEmpty() ? null : codes);
        if (r == null) return JobResult.skipped(null, Map.of("skipped", "a run is already going"));
        return toResult(r);
    }

    static List<String> codes(String list) {
        return Arrays.stream(list.split(",")).map(String::strip).filter(c -> !c.isEmpty()).distinct().toList();
    }

    /** "3 amendments: 10 operations applied, 2 failed, 1 waiting. 4 paragraphs changed; 2 duties sent back to check, 1 retired." */
    static JobResult toResult(Map<String, Object> raw) {
        long amendments = number(raw, "amendments");
        String summary = quantity(amendments, "amendment", "amendments") + ": " + number(raw, "applied") + " applied, "
                + number(raw, "failed") + " failed, " + number(raw, "pending") + " waiting. "
                + quantity(number(raw, "paragraphsChanged") + number(raw, "paragraphsInserted") + number(raw, "paragraphsDeleted"),
                "paragraph", "paragraphs") + " brought to today's text; "
                + quantity(number(raw, "dutiesReopened"), "duty", "duties") + " sent back to check, " + number(raw, "dutiesRetired") + " retired.";
        return JobResult.succeeded(summary, raw);
    }
}
