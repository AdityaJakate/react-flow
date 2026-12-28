package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.ai.AiCheckService;
import com.eqomply.rbisimplify.ai.AiProperties;
import com.eqomply.rbisimplify.ai.Simplifier;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.*;

import static com.eqomply.rbisimplify.jobs.ServiceResults.*;

/**
 * The AI checker ({@link AiCheckService}): asks whether each duty's exact sentence supports it. No schedule: it runs
 * when someone presses Run now on the admin Jobs page, and each run spends API credits.
 */
@Component
@Order(7)
public class AiCheckJob implements ScheduledJob {
    public static final String ID = "ai-check-duties";
    /** Run now option: documents=code1,code2 asks about every quoted AI duty of these documents only. */
    public static final String DOCUMENTS = "documents";

    private final AiCheckService service;
    private final Simplifier simplifier;
    private final AiProperties props;

    public AiCheckJob(AiCheckService service, Simplifier simplifier, AiProperties props) {
        this.service = service; this.simplifier = simplifier; this.props = props;
    }

    @Override public String id() { return ID; }
    @Override public String name() { return "Check duties against RBI's sentence with AI"; }
    @Override public String description() {
        return "Asks the AI whether each duty's exact sentence supports it, partly supports it or doesn't, for duties with a "
                + "calendar date and duties of documents issued in the last 30 days. Up to " + count(props.getCheckMaxDuties(), "duty")
                + " a run. Never sets a label: doubtful duties move up the review queue.";
    }
    @Override public List<String> inputs() {
        return List.of("Live AI duties with a quote that reach the calendar, or whose document was issued in the last 30 days",
                "The exact sentence each one quotes and its paragraph");
    }
    @Override public List<String> outputs() {
        return List.of("The checker's answer and reason for each duty, beside it on the review screen",
                "A place higher in the review queue for duties it doubts");
    }
    /** No schedule: Spring's "disabled" cron. */
    @Override public String cron() { return Scheduled.CRON_DISABLED; }
    @Override public boolean scheduled() { return false; }
    @Override public boolean costsCredits() { return true; }
    @Override public Optional<String> unavailableReason() { return AiJobs.unavailableReason(simplifier); }

    @Override public JobResult run() { return toResult(service.run(List.of(), props.getCheckMaxDuties())); }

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

    @Override public JobResult run(Map<String, String> options) {
        return toResult(service.run(codes(options.getOrDefault(DOCUMENTS, "")), props.getCheckMaxDuties()));
    }

    private static List<String> codes(String list) {
        return Arrays.stream(list.split(",")).map(String::strip).filter(c -> !c.isEmpty()).distinct().toList();
    }

    /** "40 duties checked: 31 supported, 7 partly, 2 not supported. 3 unchanged since last asked. ..." */
    static JobResult toResult(Map<String, Object> raw) {
        Optional<JobResult> common = skippedOrFailed(raw);
        if (common.isPresent()) return common.get();
        long checked = number(raw, "dutiesChecked");
        List<String> parts = new ArrayList<>();
        parts.add(checked == 0 ? "No duties checked" : quantity(checked, "duty", "duties") + " checked: " + grouped(number(raw, "supports"))
                + " supported, " + grouped(number(raw, "partly")) + " partly, " + grouped(number(raw, "doesNotSupport")) + " not supported");
        long same = number(raw, "skippedUnchanged");
        if (same > 0) parts.add(quantity(same, "duty", "duties") + " unchanged since last asked");
        long failed = number(raw, "failed");
        if (failed > 0) parts.add(grouped(failed) + " without a usable answer");
        long left = number(raw, "dutiesLeft");
        if (left > 0) parts.add(quantity(left, "duty", "duties") + " left for the next run");
        String summary = String.join(". ", parts) + ". " + grouped(number(raw, "inputTokens")) + " tokens in, "
                + grouped(number(raw, "outputTokens")) + " out.";
        return text(raw, "stoppedEarly").map(why -> JobResult.failed(why, summary, raw))
                .orElseGet(() -> JobResult.succeeded(summary, raw));
    }
}
