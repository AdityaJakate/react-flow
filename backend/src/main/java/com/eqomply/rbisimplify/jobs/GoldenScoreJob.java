package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.golden.GoldenScoreService;
import com.eqomply.rbisimplify.golden.GoldenScorer;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Scores the register against the hand-checked set ({@link GoldenScorer}) and keeps the score for Admin > Accuracy.
 * No schedule and no AI: it runs when an editor presses Score now or Run now.
 */
@Component
@Order(6)
public class GoldenScoreJob implements ScheduledJob {
    public static final String ID = "golden-score";

    private final GoldenScoreService service;

    public GoldenScoreJob(GoldenScoreService service) { this.service = service; }

    @Override public String id() { return ID; }
    @Override public String name() { return "Score against the hand-checked set"; }
    @Override public String description() {
        return "Compares the register's duties of the hand-checked documents with the duties labelled in the hand-checked set, "
                + "and keeps recall, precision, citation, exact sentence, meaning word and due date scores for the Accuracy page.";
    }
    @Override public List<String> inputs() {
        return List.of("The hand-checked set (one file per document)", "The register's live duties of those documents");
    }
    @Override public List<String> outputs() { return List.of("A score, overall and per document, on Admin > Accuracy"); }
    /** No schedule: Spring's "disabled" cron. */
    @Override public String cron() { return Scheduled.CRON_DISABLED; }
    @Override public boolean scheduled() { return false; }

    @Override public JobResult run() {
        return toResult(service.scoreAndKeep(null));
    }

    /** "8 documents scored: recall 41.2%, precision 63%, ..." */
    static JobResult toResult(GoldenScoreService.Run run) {
        GoldenScorer.Result r = run.result();
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("goldenRunId", run.id());
        raw.put("ranAt", run.ranAt().toString());
        raw.put("documentsScored", r.documents().size());
        raw.put("documentsNotInRegister", r.documentsNotInRegister());
        raw.put("overall", r.overall().byName());
        List<String> parts = new ArrayList<>();
        r.overall().byName().forEach((k, v) -> parts.add(label(k) + " " + (v == null ? "not measured" : percent(v))));
        String summary = ServiceResults.quantity(r.documents().size(), "document", "documents") + " scored: " + String.join(", ", parts) + ".";
        if (!r.documentsNotInRegister().isEmpty()) {
            summary += " " + ServiceResults.quantity(r.documentsNotInRegister().size(), "hand-checked document isn't", "hand-checked documents aren't")
                    + " in the register.";
        }
        return JobResult.succeeded(summary, raw);
    }

    private static String label(String key) {
        return switch (key) {
            case "citationAccuracy" -> "citation accuracy";
            case "clauseAccuracy" -> "clause accuracy";
            case "spanExact" -> "exact sentence";
            case "meaningKept" -> "meaning kept";
            case "dueAgreement" -> "due agreement";
            default -> key;
        };
    }

    private static String percent(double v) {
        return (v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v)) + "%";
    }
}
