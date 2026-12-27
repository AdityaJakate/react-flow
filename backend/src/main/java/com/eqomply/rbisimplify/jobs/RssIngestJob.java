package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.ingest.RssIngestService;
import com.eqomply.rbisimplify.seed.IngestProperties;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.eqomply.rbisimplify.jobs.ServiceResults.count;

/** RBI's RSS feeds into the editors' inbox. */
@Component
@Order(1)
public class RssIngestJob implements ScheduledJob {
    public static final String ID = "rss-ingest";

    private final RssIngestService service;
    private final IngestProperties props;

    public RssIngestJob(RssIngestService service, IngestProperties props) { this.service = service; this.props = props; }

    @Override public String id() { return ID; }
    @Override public String name() { return "Check RBI's feeds"; }
    @Override public String description() { return "Reads RBI's notification and press release RSS feeds and puts new items in the inbox."; }
    @Override public List<String> inputs() { return List.of("RBI's notification and press release RSS feeds"); }
    @Override public List<String> outputs() { return List.of("New items in the editors' inbox, each once"); }
    @Override public String cron() { return props.getCron(); }
    @Override public boolean scheduled() { return props.isEnabled(); }
    @Override public JobResult run() { return toResult(service.runAll()); }

    /** The service answers feed name to the number of new items, or to "failed: why". The run fails only when every feed did. */
    static JobResult toResult(Map<String, Object> raw) {
        if (raw.isEmpty()) return JobResult.succeeded("No feeds are turned on.", raw);
        long added = raw.values().stream().mapToLong(v -> v instanceof Number n ? n.longValue() : 0).sum();
        List<String> failures = raw.entrySet().stream().filter(e -> !(e.getValue() instanceof Number))
                .map(e -> e.getKey() + " " + e.getValue()).toList();
        String summary = count(added, "new item") + (failures.isEmpty() ? "" : "; " + count(failures.size(), "feed") + " failed");
        if (failures.size() == raw.size()) return JobResult.failed(failures.stream().collect(Collectors.joining("; ")), summary, raw);
        return JobResult.succeeded(summary, raw);
    }
}
