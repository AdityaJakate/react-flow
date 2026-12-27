package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.ingest.rbi.RbiImportProperties;
import com.eqomply.rbisimplify.ingest.rbi.RbiImportService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.eqomply.rbisimplify.jobs.ServiceResults.*;

/** Full text of catalogue documents and new notifications, read from RBI's own pages. */
@Component
@Order(2)
public class RbiImportJob implements ScheduledJob {
    public static final String ID = "rbi-import";

    private final RbiImportService service;
    private final RbiImportProperties props;

    public RbiImportJob(RbiImportService service, RbiImportProperties props) { this.service = service; this.props = props; }

    @Override public String id() { return ID; }
    @Override public String name() { return "Read RBI's pages"; }
    @Override public String description() {
        return "Reads the full text of documents that don't have it yet, and looks for new notifications on rbi.org.in. "
                + "It goes slowly, one page every few seconds.";
    }
    @Override public List<String> inputs() {
        return List.of("RBI's page for each document that has no text yet", "RBI's notification pages, from where the last run stopped",
                "RBI's list of withdrawn circulars and its FAQ pages");
    }
    @Override public List<String> outputs() {
        return List.of("Each document's chapters and paragraphs, in RBI's words", "New notifications, on the reader pages straight away",
                "Who a document covers, when its cover is still pending and its text says so", "Links between documents",
                "Where withdrawn circulars went, and RBI's FAQs");
    }
    @Override public String cron() { return props.getCron(); }
    @Override public boolean scheduled() { return props.isEnabled(); }
    @Override public JobResult run() { return toResult(service.runAll()); }

    /** A run that stopped because RBI's site couldn't be reached counts as failed, with what it did before that. */
    static JobResult toResult(Map<String, Object> raw) {
        Optional<JobResult> common = skippedOrFailed(raw);
        if (common.isPresent()) return common.get();
        Map<?, ?> text = section(raw, "text"), notes = section(raw, "notifications");
        long asked = number(text, "asked"), failed = number(text, "failed");
        String textPart = asked == 0 ? "No documents were waiting for text"
                : "Text read for " + number(text, "loaded") + " of " + count(asked, "document") + (failed > 0 ? ", " + failed + " failed" : "");
        String summary = textPart + ". " + count(number(notes, "added"), "new notification") + ".";
        Optional<String> stopped = text(text, "stopped").or(() -> text(notes, "stopped"));
        return stopped.map(why -> JobResult.failed(why, summary, raw)).orElseGet(() -> JobResult.succeeded(summary, raw));
    }
}
