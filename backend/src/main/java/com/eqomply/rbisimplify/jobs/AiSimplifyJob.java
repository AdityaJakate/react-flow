package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.ai.AiProperties;
import com.eqomply.rbisimplify.ai.AiSimplifyService;
import com.eqomply.rbisimplify.ai.Simplifier;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static com.eqomply.rbisimplify.jobs.ServiceResults.*;

/** AI summaries, obligations and penalties for documents whose full text is in. Each run spends API credits. */
@Component
@Order(3)
public class AiSimplifyJob implements ScheduledJob {
    public static final String ID = "ai-simplify";

    private final AiSimplifyService service;
    private final Simplifier simplifier;
    private final AiProperties props;

    public AiSimplifyJob(AiSimplifyService service, Simplifier simplifier, AiProperties props) {
        this.service = service; this.simplifier = simplifier; this.props = props;
    }

    @Override public String id() { return ID; }
    @Override public String name() { return "Simplify with AI"; }
    @Override public String description() {
        return "Writes a plain summary, obligations and penalties for documents whose full text is in, up to "
                + count(props.getMaxDocumentsPerRun(), "document") + " a run.";
    }
    @Override public List<String> inputs() { return List.of("Documents whose full text is in and that the AI hasn't read yet"); }
    @Override public List<String> outputs() {
        return List.of("A plain summary, duties and penalty notes for each document, shown as written by AI and not checked",
                "Duties added, changed or retired, in the register's change log");
    }
    @Override public String cron() { return props.getCron(); }
    @Override public boolean scheduled() { return props.isEnabled(); }
    @Override public boolean costsCredits() { return true; }

    @Override public Optional<String> unavailableReason() { return AiJobs.unavailableReason(simplifier); }

    @Override public JobResult run() { return toResult(service.run(props.getMaxDocumentsPerRun())); }

    /** Counts per outcome and tokens used. Stopping after several failures in a row counts as a failed run. */
    static JobResult toResult(Map<String, Object> raw) {
        Optional<JobResult> common = skippedOrFailed(raw);
        if (common.isPresent()) return common.get();
        Map<?, ?> outcomes = section(raw, "outcomes");
        String done = outcomes.isEmpty() ? "No documents were waiting"
                : outcomes.entrySet().stream().map(e -> e.getValue() + " " + String.valueOf(e.getKey()).toLowerCase(Locale.ROOT))
                        .collect(Collectors.joining(", "));
        String summary = done + ". " + grouped(number(raw, "inputTokens")) + " tokens in, " + grouped(number(raw, "outputTokens")) + " out.";
        return text(raw, "stoppedEarly").map(why -> JobResult.failed(why, summary, raw))
                .orElseGet(() -> JobResult.succeeded(summary, raw));
    }
}
