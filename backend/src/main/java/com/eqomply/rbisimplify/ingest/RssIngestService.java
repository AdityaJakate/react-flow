package com.eqomply.rbisimplify.ingest;

import com.eqomply.rbisimplify.seed.IngestProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/** Reads each enabled RSS feed and puts items it has not seen before into the editors' inbox. */
@Service
public class RssIngestService {
    private static final Logger log = LoggerFactory.getLogger(RssIngestService.class);

    private final FeedSourceRepository feeds;
    private final InboxItemRepository inbox;
    private final IngestProperties props;
    private final TransactionTemplate tx;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    public RssIngestService(FeedSourceRepository feeds, InboxItemRepository inbox, IngestProperties props, TransactionTemplate tx) {
        this.feeds = feeds; this.inbox = inbox; this.props = props; this.tx = tx;
    }

    @Scheduled(cron = "${app.ingest.cron}", zone = "Asia/Kolkata")
    public void scheduled() {
        if (props.isEnabled()) runAll();
    }

    public Map<String, Object> runAll() {
        Map<String, Object> result = new LinkedHashMap<>();
        for (FeedSource f : feeds.findByEnabledTrue()) {
            try {
                int added = run(f);
                result.put(f.name, added);
            } catch (Exception e) {
                log.warn("Feed {} failed: {}", f.url, e.toString());
                String why = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                tx.executeWithoutResult(s -> { FeedSource x = feeds.findById(f.id).orElseThrow(); x.lastRunAt = Instant.now(); x.lastError = why; });
                result.put(f.name, "failed: " + why);
            }
        }
        return result;
    }

    int run(FeedSource f) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(f.url)).timeout(Duration.ofSeconds(40))
                .header("User-Agent", "rbi-simplify/0.1 (RSS reader)").GET().build();
        HttpResponse<byte[]> res = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
        if (res.statusCode() != 200) throw new IllegalStateException("HTTP " + res.statusCode());
        return parseAndStore(f.id, res.body());
    }

    int parseAndStore(Long feedId, byte[] xml) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        dbf.setExpandEntityReferences(false);
        NodeList items = dbf.newDocumentBuilder().parse(new ByteArrayInputStream(xml)).getElementsByTagName("item");
        Integer added = tx.execute(s -> {
            FeedSource feed = feeds.findById(feedId).orElseThrow();
            int n = 0;
            for (int i = 0; i < items.getLength(); i++) {
                Element e = (Element) items.item(i);
                String link = child(e, "link");
                String guid = child(e, "guid");
                if (guid == null) guid = link;
                String title = child(e, "title");
                if (guid == null || title == null || inbox.existsByGuid(guid)) continue;
                InboxItem it = new InboxItem();
                it.feed = feed; it.guid = guid; it.title = title.trim(); it.link = link == null ? null : link.trim();
                it.publishedAt = parseDate(child(e, "pubDate"));
                inbox.save(it);
                n++;
            }
            feed.lastRunAt = Instant.now(); feed.lastError = null;
            return n;
        });
        return added == null ? 0 : added;
    }

    private static String child(Element e, String tag) {
        NodeList l = e.getElementsByTagName(tag);
        return l.getLength() == 0 ? null : l.item(0).getTextContent();
    }

    /** Reads RSS dates such as "Sat, 12 Dec 2026 18:30:00 GMT". The weekday is ignored, and a date with no zone is read as IST. */
    static Instant parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        String t = s.trim().replaceFirst("^[A-Za-z]{3,9},\\s*", "");
        java.util.Locale en = java.util.Locale.ENGLISH;
        for (String p : new String[] {"d MMM yyyy HH:mm:ss zzz", "d MMM yyyy HH:mm:ss Z", "d MMM yyyy HH:mm zzz"}) {
            try { return ZonedDateTime.parse(t, DateTimeFormatter.ofPattern(p, en)).toInstant(); }
            catch (Exception ignored) { /* try the next form */ }
        }
        try {
            return java.time.LocalDateTime.parse(t, DateTimeFormatter.ofPattern("d MMM yyyy HH:mm:ss", en))
                    .atZone(java.time.ZoneId.of("Asia/Kolkata")).toInstant();
        } catch (Exception e) { return null; }
    }
}
