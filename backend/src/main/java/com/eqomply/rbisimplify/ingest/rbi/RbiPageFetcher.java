package com.eqomply.rbisimplify.ingest.rbi;

import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Reads one page of RBI's website, politely: only pages under the configured base address, with a plain user agent,
 * and a pause ({@link #pause()}, app.rbi-import.delay-ms) that callers take between two requests.
 */
@Component
public class RbiPageFetcher {
    /** How long one ordinary RBI page may take to arrive. */
    public static final Duration PAGE_TIMEOUT = Duration.ofSeconds(60);

    private final RbiImportProperties props;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    public RbiPageFetcher(RbiImportProperties props) { this.props = props; }

    /** The address of one of RBI's scripts on the configured base, e.g. "NotificationUser.aspx?Id=1&Mode=0". */
    public String pageUrl(String script) { return props.getBaseUrl() + script; }

    public String fetch(String url) throws Exception { return fetch(url, PAGE_TIMEOUT); }

    /** The page as text. Refuses addresses outside the base, and fails on any answer but 200. */
    public String fetch(String url, Duration timeout) throws Exception {
        if (!url.startsWith(props.getBaseUrl())) throw new IllegalArgumentException("Not a page under " + props.getBaseUrl() + ": " + url);
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(timeout)
                .header("User-Agent", "rbi-simplify/0.1 (reads public RBI pages)").GET().build();
        HttpResponse<byte[]> res = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
        if (res.statusCode() != 200) throw new IllegalStateException("HTTP " + res.statusCode() + " from " + url);
        return new String(res.body(), StandardCharsets.UTF_8);
    }

    /** The pause between two requests to RBI, so reading never loads their site. */
    public void pause() throws InterruptedException { Thread.sleep(props.getDelayMs()); }
}
