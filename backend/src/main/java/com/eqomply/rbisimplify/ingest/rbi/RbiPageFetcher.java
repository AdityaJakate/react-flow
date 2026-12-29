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

    /** RBI's own hosts, the only ones a linked file (an annex PDF) is read from. */
    public static final java.util.Set<String> FILE_HOSTS = java.util.Set.of("rbi.org.in", "www.rbi.org.in", "rbidocs.rbi.org.in");

    /** True for an http(s) address on one of {@link #FILE_HOSTS}. */
    public static boolean allowedFile(String url) {
        if (url == null) return false;
        try {
            URI u = URI.create(url.strip());
            String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(java.util.Locale.ROOT);
            String host = u.getHost() == null ? "" : u.getHost().toLowerCase(java.util.Locale.ROOT);
            return (scheme.equals("https") || scheme.equals("http")) && FILE_HOSTS.contains(host) && u.getUserInfo() == null
                    && (u.getPort() == -1 || u.getPort() == 80 || u.getPort() == 443);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** A file was larger than the cap. */
    public static class TooLarge extends Exception {
        public TooLarge(String message) { super(message); }
    }

    private final HttpClient files = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20))
            .followRedirects(HttpClient.Redirect.NEVER).build();

    /**
     * A linked file's bytes, such as an annex PDF: only from {@link #FILE_HOSTS}, each redirect checked the same way (at
     * most three), and never more than {@code maxBytes}.
     *
     * @throws IllegalArgumentException for an address that isn't on RBI's hosts
     * @throws TooLarge                 when the file is over {@code maxBytes}
     */
    public byte[] fetchFile(String url, long maxBytes) throws Exception {
        String at = url;
        for (int hop = 0; hop < 4; hop++) {
            if (!allowedFile(at)) throw new IllegalArgumentException("Not one of RBI's hosts: " + at);
            HttpRequest req = HttpRequest.newBuilder(URI.create(at.strip())).timeout(PAGE_TIMEOUT)
                    .header("User-Agent", "rbi-simplify/0.1 (reads public RBI pages)").GET().build();
            HttpResponse<java.io.InputStream> res = files.send(req, HttpResponse.BodyHandlers.ofInputStream());
            int code = res.statusCode();
            if (code >= 300 && code < 400) {
                String next = res.headers().firstValue("Location").orElse(null);
                res.body().close();
                if (next == null) throw new IllegalStateException("HTTP " + code + " with no address from " + at);
                at = URI.create(at.strip()).resolve(next).toString();
                continue;
            }
            try (java.io.InputStream in = res.body()) {
                if (code != 200) throw new IllegalStateException("HTTP " + code + " from " + at);
                return capped(in, res.headers().firstValueAsLong("Content-Length").orElse(-1), maxBytes);
            }
        }
        throw new IllegalStateException("Too many redirects from " + url);
    }

    /**
     * The bytes of {@code in}, never reading more than {@code maxBytes} + 1 of them. {@code declared}: the length the
     * server gave (-1 for none).
     *
     * @throws TooLarge when the declared length or the bytes read are over {@code maxBytes}
     */
    static byte[] capped(java.io.InputStream in, long declared, long maxBytes) throws java.io.IOException, TooLarge {
        if (declared > maxBytes) throw new TooLarge("The file is " + declared + " bytes, over the " + maxBytes + " byte limit.");
        byte[] got = in.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, maxBytes + 1));
        if (got.length > maxBytes) throw new TooLarge("The file is over the " + maxBytes + " byte limit.");
        return got;
    }

    /** The pause between two requests to RBI, so reading never loads their site. */
    public void pause() throws InterruptedException { Thread.sleep(props.getDelayMs()); }
}
