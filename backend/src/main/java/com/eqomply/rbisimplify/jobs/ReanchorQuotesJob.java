package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.obligation.QuoteReanchor;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.eqomply.rbisimplify.jobs.ServiceResults.*;

/**
 * The cutover to exact quotes ({@link QuoteReanchor}): places every live AI duty's quote on its exact sentence and
 * works out its checks again. No schedule and no AI: it runs when an editor presses Run now, as often as needed.
 */
@Component
@Order(5)
public class ReanchorQuotesJob implements ScheduledJob {
    public static final String ID = "re-anchor-quotes";

    private final QuoteReanchor service;

    public ReanchorQuotesJob(QuoteReanchor service) { this.service = service; }

    @Override public String id() { return ID; }
    @Override public String name() { return "Place quotes on their exact sentence"; }
    @Override public String description() {
        return "Moves each AI duty's quote to the one sentence of the cited paragraph that sets it, tells apart paragraphs "
                + "numbered the same in different chapters, and runs the automatic checks again. Keeps codes, titles and review marks.";
    }
    @Override public List<String> inputs() {
        return List.of("Live AI duties and their stored quotes", "RBI's stored text of the paragraphs they cite");
    }
    @Override public List<String> outputs() {
        return List.of("Each quote's exact sentence, where it sits and the paragraph's fingerprint", "The clause address",
                "The automatic checks and labels");
    }
    /** No schedule: Spring's "disabled" cron. */
    @Override public String cron() { return Scheduled.CRON_DISABLED; }
    @Override public boolean scheduled() { return false; }

    @Override public JobResult run() {
        QuoteReanchor.Report r = service.run();
        if (r == null) return JobResult.skipped(null, Map.of("skipped", "a run is already going"));
        return toResult(r);
    }

    /** "22,250 AI duties: 120 placed in RBI's text, 22,100 placed in their stored quote (RBI's text not stored), ..." */
    static JobResult toResult(QuoteReanchor.Report r) {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("ranAt", r.ranAt().toString());
        raw.put("liveAiDuties", r.liveAiDuties());
        raw.put("anchored", r.anchored());
        raw.put("noSource", r.noSource());
        raw.put("unchanged", r.unchanged());
        raw.put("ambiguous", r.ambiguous());
        raw.put("notFound", r.notFound());
        raw.put("noQuote", r.noQuote());
        raw.put("autoChecked", r.autoChecked());
        raw.put("awaitingReanchor", r.awaitingReanchor());
        List<String> parts = new ArrayList<>();
        parts.add(grouped(r.anchored()) + " placed in RBI's text");
        parts.add(grouped(r.noSource()) + " placed in their stored quote (RBI's text not stored)");
        if (r.unchanged() > 0) parts.add(grouped(r.unchanged()) + " already placed");
        parts.add(grouped(r.ambiguous()) + " ambiguous");
        if (r.notFound() > 0) parts.add(grouped(r.notFound()) + " not found in RBI's text");
        if (r.noQuote() > 0) parts.add(grouped(r.noQuote()) + " with no quote");
        String summary = quantity(r.liveAiDuties(), "AI duty", "AI duties") + ": " + String.join(", ", parts) + ". "
                + quantity(r.autoChecked(), "duty passes", "duties pass") + " every automatic check.";
        return JobResult.succeeded(summary, raw);
    }
}
