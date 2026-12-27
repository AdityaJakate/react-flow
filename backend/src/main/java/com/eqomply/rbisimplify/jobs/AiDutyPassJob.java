package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.ai.AiDutyPassService;
import com.eqomply.rbisimplify.ai.AiProperties;
import com.eqomply.rbisimplify.ai.Simplifier;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.eqomply.rbisimplify.jobs.ServiceResults.*;

/**
 * The paid AI pass that fills in due wording and duty types the rules couldn't settle. It has no schedule: it runs
 * only when someone presses Run now on the admin Jobs page, and each run spends API credits.
 */
@Component
@Order(4)
public class AiDutyPassJob implements ScheduledJob {
    public static final String ID = "ai-duty-pass";

    private final AiDutyPassService service;
    private final Simplifier simplifier;
    private final AiProperties props;

    public AiDutyPassJob(AiDutyPassService service, Simplifier simplifier, AiProperties props) {
        this.service = service; this.simplifier = simplifier; this.props = props;
    }

    @Override public String id() { return ID; }
    @Override public String name() { return "Fill in due dates and duty types with AI"; }
    @Override public String description() {
        return "For AI duties the rules left undated or could only sort as \"process\", asks the AI when each is due, copied "
                + "word for word from RBI's text, and what kind of duty it is. Up to " + count(props.getDutyPassMaxDocuments(), "document")
                + " a run; the next run carries on.";
    }
    @Override public List<String> inputs() {
        return List.of("AI duties that the rules left undated or could only sort as process", "RBI's text of the paragraphs each one cites");
    }
    @Override public List<String> outputs() {
        return List.of("Due rules whose wording is found word for word in RBI's text", "Duty types and functions");
    }
    /** No schedule: Spring's "disabled" cron. */
    @Override public String cron() { return Scheduled.CRON_DISABLED; }
    @Override public boolean scheduled() { return false; }
    @Override public boolean costsCredits() { return true; }
    @Override public Optional<String> unavailableReason() { return AiJobs.unavailableReason(simplifier); }

    @Override public JobResult run() { return toResult(service.run(props.getDutyPassMaxDocuments())); }

    /** "12 documents done: 30 duties dated, 41 sorted, 5 wordings not found in the text. ..." Five failures in a row fail the run. */
    static JobResult toResult(Map<String, Object> raw) {
        Optional<JobResult> common = skippedOrFailed(raw);
        if (common.isPresent()) return common.get();
        long done = number(raw, "documentsDone");
        String work = done == 0 ? "No documents done"
                : count(done, "document") + " done: " + quantity(number(raw, "dutiesDated"), "duty", "duties") + " dated, "
                  + grouped(number(raw, "dutiesSorted")) + " sorted, "
                  + quantity(number(raw, "wordingsNotInText"), "wording", "wordings") + " not found in the text";
        List<String> parts = new ArrayList<>(List.of(work));
        long failed = number(raw, "documentsFailed");
        if (failed > 0) parts.add(grouped(failed) + " failed");
        long left = number(raw, "documentsLeft");
        if (left > 0) parts.add(count(left, "document") + " left for the next run");
        long waiting = number(raw, "waitingForText");
        if (waiting > 0) parts.add(count(waiting, "document") + " waiting for RBI's text");
        String summary = String.join(". ", parts) + ". " + grouped(number(raw, "inputTokens")) + " tokens in, "
                + grouped(number(raw, "outputTokens")) + " out.";
        return text(raw, "stoppedEarly").map(why -> JobResult.failed(why, summary, raw))
                .orElseGet(() -> JobResult.succeeded(summary, raw));
    }
}
