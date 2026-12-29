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

    /** The longest one linked file (each hop of it) may take, headers and body together, so a slow server can't hold an import. */
    static final Duration FILE_TIMEOUT = Duration.ofSeconds(90);

    /**
     * A linked file's bytes, such as an annex PDF: only from {@link #FILE_HOSTS}, each redirect checked the same way (at
     * most three), never more than {@code maxBytes} read (the download stops as soon as it passes the cap), and at most
     * {@link #FILE_TIMEOUT} for each request, body included.
     *
     * @throws IllegalArgumentException for an address that isn't on RBI's hosts
     * @throws TooLarge                 when the file is over {@code maxBytes}
     */
    public byte[] fetchFile(String url, long maxBytes) throws Exception {
        return fetchFile(url, maxBytes, RbiPageFetcher::allowedFile, FILE_TIMEOUT);
    }

    /** {@link #fetchFile(String, long)} with the host test and the time allowed given; for tests. */
    byte[] fetchFile(String url, long maxBytes, java.util.function.Predicate<String> allowed, Duration timeout) throws Exception {
        String at = url;
        for (int hop = 0; hop < 4; hop++) {
            if (!allowed.test(at)) throw new IllegalArgumentException("Not one of RBI's hosts: " + at);
            HttpRequest req = HttpRequest.newBuilder(URI.create(at.strip())).timeout(timeout)
                    .header("User-Agent", "rbi-simplify/0.1 (reads public RBI pages)").GET().build();
            java.util.concurrent.CompletableFuture<HttpResponse<byte[]>> pending = files.sendAsync(req, info -> {
                // Only a 200's body is read; a redirect's or an error's is thrown away unread.
                if (info.statusCode() != 200) return HttpResponse.BodySubscribers.replacing(new byte[0]);
                long declared = info.headers().firstValueAsLong("Content-Length").orElse(-1);
                return new CappedBody(declared, maxBytes);
            });
            HttpResponse<byte[]> res;
            try {
                res = pending.get(timeout.toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS);
            } catch (java.util.concurrent.TimeoutException e) {
                pending.cancel(true);
                throw new java.net.http.HttpTimeoutException("No complete answer within " + timeout.toSeconds() + " seconds from " + at);
            } catch (java.util.concurrent.ExecutionException e) {
                Throwable c = e.getCause();
                for (Throwable x = c; x != null; x = x.getCause()) if (x instanceof TooLarge t) throw t;
                if (c instanceof Exception x) throw x;
                throw e;
            }
            int code = res.statusCode();
            if (code >= 300 && code < 400) {
                String next = res.headers().firstValue("Location").orElse(null);
                if (next == null) throw new IllegalStateException("HTTP " + code + " with no address from " + at);
                at = URI.create(at.strip()).resolve(next.strip()).toString();
                continue;
            }
            if (code != 200) throw new IllegalStateException("HTTP " + code + " from " + at);
            return res.body();
        }
        throw new IllegalStateException("Too many redirects from " + url);
    }

    /** Collects a body up to the cap and cancels the download the moment it passes it (or when the declared length does). */
    static final class CappedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final java.util.concurrent.CompletableFuture<byte[]> result = new java.util.concurrent.CompletableFuture<>();
        private final java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        private final long declared, maxBytes;
        private java.util.concurrent.Flow.Subscription subscription;
        private long read;

        CappedBody(long declared, long maxBytes) { this.declared = declared; this.maxBytes = maxBytes; }

        @Override public java.util.concurrent.CompletionStage<byte[]> getBody() { return result; }

        @Override public void onSubscribe(java.util.concurrent.Flow.Subscription s) {
            subscription = s;
            if (declared > maxBytes) {
                s.cancel();
                result.completeExceptionally(new TooLarge("The file is " + declared + " bytes, over the " + maxBytes + " byte limit."));
                return;
            }
            s.request(1);
        }

        @Override public void onNext(java.util.List<java.nio.ByteBuffer> items) {
            if (result.isDone()) return;
            for (java.nio.ByteBuffer b : items) {
                read += b.remaining();
                if (read > maxBytes) {
                    subscription.cancel();
                    result.completeExceptionally(new TooLarge("The file is over the " + maxBytes + " byte limit."));
                    return;
                }
                byte[] chunk = new byte[b.remaining()];
                b.get(chunk);
                out.write(chunk, 0, chunk.length);
            }
            subscription.request(1);
        }

        @Override public void onError(Throwable t) { result.completeExceptionally(t); }

        @Override public void onComplete() { result.complete(out.toByteArray()); }
    }

    /** The pause between two requests to RBI, so reading never loads their site. */
    public void pause() throws InterruptedException { Thread.sleep(props.getDelayMs()); }
}
