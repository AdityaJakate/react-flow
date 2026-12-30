package com.eqomply.rbisimplify.ingest.rbi;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The linked-file download on a local server: the host test on every redirect, the cap while the body streams in (with
 * and without a declared length), and the time allowed for the whole answer. The bytes served are made up for the test.
 */
class RbiPageFetcherFileTest {
    private HttpServer server;
    private String base;
    private final RbiPageFetcher fetcher = new RbiPageFetcher(new RbiImportProperties());
    /** Only this test server counts as allowed: stands in for RBI's hosts. */
    private Predicate<String> local;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok.pdf", x -> {
            byte[] b = "%PDF-test".getBytes();
            x.sendResponseHeaders(200, b.length);
            try (OutputStream o = x.getResponseBody()) { o.write(b); }
        });
        server.createContext("/big-declared.pdf", x -> {
            x.sendResponseHeaders(200, 5000);
            try (OutputStream o = x.getResponseBody()) { o.write(new byte[5000]); } catch (Exception ignored) {}
        });
        server.createContext("/big-streamed.pdf", x -> {
            x.sendResponseHeaders(200, 0); // chunked: no length declared
            try (OutputStream o = x.getResponseBody()) {
                for (int i = 0; i < 100; i++) { o.write(new byte[1000]); o.flush(); }
            } catch (Exception ignored) {
                // the client stops reading once it passes the cap
            }
        });
        server.createContext("/to-ok", x -> { x.getResponseHeaders().add("Location", "/ok.pdf"); x.sendResponseHeaders(302, -1); x.close(); });
        server.createContext("/to-elsewhere", x -> {
            x.getResponseHeaders().add("Location", "http://169.254.169.254/latest/meta-data/");
            x.sendResponseHeaders(302, -1);
            x.close();
        });
        server.createContext("/loop", x -> { x.getResponseHeaders().add("Location", "/loop"); x.sendResponseHeaders(302, -1); x.close(); });
        server.createContext("/slow.pdf", x -> {
            x.sendResponseHeaders(200, 0);
            try (OutputStream o = x.getResponseBody()) {
                o.write("%PDF".getBytes());
                o.flush();
                Thread.sleep(3000);
            } catch (Exception ignored) {}
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        local = u -> u.startsWith(base + "/");
    }

    @AfterEach
    void stop() { server.stop(0); }

    @Test
    void readsAFileAndFollowsAnAllowedRedirect() throws Exception {
        assertArrayEquals("%PDF-test".getBytes(), fetcher.fetchFile(base + "/ok.pdf", 1000, local, Duration.ofSeconds(10)));
        assertArrayEquals("%PDF-test".getBytes(), fetcher.fetchFile(base + "/to-ok", 1000, local, Duration.ofSeconds(10)));
    }

    @Test
    void aRedirectToAnotherHostIsRefusedBeforeItIsFetched() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> fetcher.fetchFile(base + "/to-elsewhere", 1000, local, Duration.ofSeconds(10)));
        assertTrue(e.getMessage().contains("169.254.169.254"), e.getMessage());
        assertThrows(IllegalStateException.class, () -> fetcher.fetchFile(base + "/loop", 1000, local, Duration.ofSeconds(10)),
                "at most three redirects");
    }

    @Test
    void theCapHoldsWithAndWithoutADeclaredLength() {
        assertThrows(RbiPageFetcher.TooLarge.class, () -> fetcher.fetchFile(base + "/big-declared.pdf", 1000, local, Duration.ofSeconds(10)));
        assertThrows(RbiPageFetcher.TooLarge.class, () -> fetcher.fetchFile(base + "/big-streamed.pdf", 10_000, local, Duration.ofSeconds(10)));
    }

    @Test
    void aSlowBodyRunsOutOfTime() {
        long t0 = System.nanoTime();
        assertThrows(HttpTimeoutException.class, () -> fetcher.fetchFile(base + "/slow.pdf", 1000, local, Duration.ofMillis(800)));
        assertTrue(System.nanoTime() - t0 < 2_500_000_000L, "gave up on time, before the body ended");
    }

    @Test
    void theRealHostTestRefusesTheTestServer() {
        assertThrows(IllegalArgumentException.class, () -> fetcher.fetchFile(base + "/ok.pdf", 1000));
    }
}
