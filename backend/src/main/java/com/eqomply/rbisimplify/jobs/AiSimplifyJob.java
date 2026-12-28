package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.ai.AiProperties;
import com.eqomply.rbisimplify.ai.AiSimplifyService;
import com.eqomply.rbisimplify.ai.Simplifier;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static com.eqomply.rbisimplify.jobs.ServiceResults.*;

/** AI summaries, obligations and penalties for documents whose full text is in. Each run spends API credits. */
@Component
@Order(3)
public class AiSimplifyJob implements ScheduledJob {
    public static final String ID = AiSimplifyService.JOB;
    /** Run now options: shadow=true sends answers to the shadow candidates; documents=code1,code2 names the documents. */
    public static final String SHADOW = "shadow";
    public static final String DOCUMENTS = "documents";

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

    @Override public Map<String, String> checkOptions(Map<String, String> options) {
        Map<String, String> out = new LinkedHashMap<>();
        for (var e : options.entrySet()) {
            String v = e.getValue() == null ? "" : e.getValue().strip();
            switch (e.getKey()) {
                case SHADOW -> {
                    if (!Set.of("true", "false").contains(v.toLowerCase(Locale.ROOT))) {
                        throw new IllegalArgumentException("shadow is true or false, not \"" + v + "\".");
                    }
                    out.put(SHADOW, v.toLowerCase(Locale.ROOT));
                }
                case DOCUMENTS -> {
                    if (codes(v).isEmpty()) throw new IllegalArgumentException("documents names at least one document code.");
                    out.put(DOCUMENTS, String.join(",", codes(v)));
                }
                default -> throw new IllegalArgumentException("The job " + ID + " takes the options shadow and documents, not " + e.getKey() + ".");
            }
        }
        return out;
    }

    @Override public JobResult run(Map<String, String> options) {
        boolean shadow = "true".equals(options.get(SHADOW));
        List<String> codes = codes(options.getOrDefault(DOCUMENTS, ""));
        int limit = codes.isEmpty() ? props.getMaxDocumentsPerRun() : codes.size();
        return toResult(service.run(limit, new AiSimplifyService.RunOptions(shadow, codes)));
    }

    private static List<String> codes(String list) {
        return Arrays.stream(list.split(",")).map(String::strip).filter(c -> !c.isEmpty()).distinct().toList();
    }

    /** Counts per outcome and tokens used. Stopping after several failures in a row counts as a failed run. */
    static JobResult toResult(Map<String, Object> raw) {
        Optional<JobResult> common = skippedOrFailed(raw);
        if (common.isPresent()) return common.get();
        Map<?, ?> outcomes = section(raw, "outcomes");
        String done = outcomes.isEmpty() ? "No documents were waiting"
                : outcomes.entrySet().stream().map(e -> e.getValue() + " " + String.valueOf(e.getKey()).toLowerCase(Locale.ROOT))
                        .collect(Collectors.joining(", "));
        String summary = (Boolean.TRUE.equals(raw.get("shadow")) ? "Shadow run, nothing changed in the register: " : "")
                + done + ". " + grouped(number(raw, "inputTokens")) + " tokens in, " + grouped(number(raw, "outputTokens")) + " out.";
        return text(raw, "stoppedEarly").map(why -> JobResult.failed(why, summary, raw))
                .orElseGet(() -> JobResult.succeeded(summary, raw));
    }
}
