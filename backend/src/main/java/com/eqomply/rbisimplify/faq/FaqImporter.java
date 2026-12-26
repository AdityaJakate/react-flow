package com.eqomply.rbisimplify.faq;

import com.eqomply.rbisimplify.ingest.rbi.RbiImportStep;
import com.eqomply.rbisimplify.ingest.rbi.RbiPageFetcher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Date;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Keeps RBI's FAQs: reads RBI's FAQ index and then each FAQ page listed on it, one request at a time with the RBI
 * import's pause between requests ({@link RbiPageFetcher}), parses the questions ({@link FaqPageParser}) and stores
 * them ({@link FaqStore}); pages RBI stops listing are removed. A page that holds no questions (some FAQs are only a
 * PDF) is not stored.
 * <p>
 * It is a step of the nightly RBI import (so app.rbi-import.enabled governs it) and reads RBI at most once every
 * app.faq.interval-days days (default 7), counted from the last attempt, even across restarts. Every night, read or not,
 * it rebuilds the links from questions to documents ({@link FaqLinkBackfill}), so they follow the night's new text.
 */
@Component
public class FaqImporter implements RbiImportStep {
    private static final Logger log = LoggerFactory.getLogger(FaqImporter.class);

    static final String INDEX = "FAQDisplay.aspx";
    /** import_cursor row holding the day (epoch day, India time) of the last attempt. */
    static final String LAST_DAY = "faq-pages-day";
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final int MAX_FAILURES_SHOWN = 20;

    private final RbiPageFetcher fetcher;
    private final FaqStore store;
    private final FaqLinkBackfill links;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final int intervalDays;
    private final int maxPages;
    private volatile Map<String, Object> lastRun;

    public FaqImporter(RbiPageFetcher fetcher, FaqStore store, FaqLinkBackfill links, JdbcTemplate jdbc, Clock clock,
                       @Value("${app.faq.interval-days:7}") int intervalDays, @Value("${app.faq.max-pages:250}") int maxPages) {
        this.fetcher = fetcher; this.store = store; this.links = links; this.jdbc = jdbc; this.clock = clock;
        this.intervalDays = Math.max(1, intervalDays); this.maxPages = Math.max(1, maxPages);
    }

    @Override
    public String key() { return "faqs"; }

    @Override
    public Map<String, Object> run() {
        LocalDate today = LocalDate.now(clock.withZone(INDIA));
        LocalDate next = nextAttemptOn();
        Map<String, Object> result = new LinkedHashMap<>();
        if (next != null && today.isBefore(next)) {
            result.put("skipped", "RBI's FAQs were read less than " + intervalDays + " days ago");
            result.put("nextAttemptOn", next.toString());
            result.put("links", relink());
            return result;
        }
        setLastAttemptDay(today);
        result.put("startedAt", Instant.now(clock).toString());
        try {
            read(today, result);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            result.put("error", "interrupted");
        } catch (Exception e) {
            String why = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            log.warn("RBI FAQs not read: {}", why);
            result.put("error", why);
        }
        result.put("itemsStored", count("select count(*) from faq_item"));
        result.put("links", relink());
        result.put("finishedAt", Instant.now(clock).toString());
        lastRun = result;
        return result;
    }

    private void read(LocalDate today, Map<String, Object> result) throws Exception {
        String indexUrl = indexUrl();
        fetcher.pause();
        List<FaqIndexEntry> listed = FaqIndexParser.parse(fetcher.fetch(indexUrl), indexUrl);
        if (listed.isEmpty()) throw new IllegalStateException("no FAQs listed on " + indexUrl);
        result.put("pagesListed", listed.size());
        Map<FaqStore.Outcome, Integer> outcomes = new EnumMap<>(FaqStore.Outcome.class);
        List<Map<String, String>> failed = new ArrayList<>();
        List<Map<String, Object>> numberGaps = new ArrayList<>();
        int read = 0, withoutQuestions = 0, failures = 0;
        for (FaqIndexEntry entry : listed.subList(0, Math.min(listed.size(), maxPages))) {
            String url = pageUrl(entry.externalId());
            try {
                fetcher.pause();
                FaqPage page = FaqPageParser.parse(fetcher.fetch(url), url);
                read++;
                if (page.items().isEmpty()) { withoutQuestions++; continue; }
                List<String> gaps = FaqPageParser.numberingGaps(page.items());
                if (!gaps.isEmpty() && numberGaps.size() < MAX_FAILURES_SHOWN) numberGaps.add(Map.of("url", url, "gaps", gaps));
                outcomes.merge(store.store(page, entry, today), 1, Integer::sum);
            } catch (InterruptedException e) {
                throw e;
            } catch (Exception e) {
                failures++;
                if (failed.size() < MAX_FAILURES_SHOWN) failed.add(Map.of("url", url, "error", String.valueOf(e.getMessage())));
                log.warn("RBI FAQ page not read: {}: {}", url, e.getMessage());
            }
        }
        // Every listed page counts as listed, also those past the cap that weren't read this time.
        Set<String> listedIds = new HashSet<>();
        for (FaqIndexEntry entry : listed) listedIds.add(entry.externalId());
        int removed = store.removeUnlisted(listedIds);
        result.put("pagesRead", read);
        result.put("pagesAdded", outcomes.getOrDefault(FaqStore.Outcome.ADDED, 0));
        result.put("pagesChanged", outcomes.getOrDefault(FaqStore.Outcome.CHANGED, 0));
        result.put("pagesUnchanged", outcomes.getOrDefault(FaqStore.Outcome.UNCHANGED, 0));
        result.put("pagesWithoutQuestions", withoutQuestions);
        result.put("pagesFailed", failures);
        result.put("pagesRemoved", Math.max(removed, 0));
        if (removed < 0) result.put("removalHeld", true);
        if (listed.size() > maxPages) result.put("pagesNotReadOverCap", listed.size() - maxPages);
        if (!failed.isEmpty()) result.put("failed", failed);
        // A skip in RBI's numbering usually means a question was read into the answer before it: worth a look.
        if (!numberGaps.isEmpty()) result.put("pagesWithNumberGaps", numberGaps);
        log.info("RBI FAQs read: {} listed, {} read, {} without questions, {} failed, outcomes {}", listed.size(), read,
                withoutQuestions, failures, outcomes);
    }

    private Map<String, Integer> relink() {
        return links.runNow().links();
    }

    @Override
    public Map<String, Object> status() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("indexUrl", indexUrl());
        LocalDate last = lastAttemptDay();
        s.put("lastAttemptOn", last == null ? null : last.toString());
        LocalDate next = nextAttemptOn();
        s.put("nextAttemptOn", next == null ? null : next.toString());
        s.put("lastRun", lastRun);
        Map<String, Object> stored = new LinkedHashMap<>();
        stored.put("pages", count("select count(*) from rbi_faq"));
        stored.put("items", count("select count(*) from faq_item"));
        Date readOn = jdbc.queryForObject("select max(read_on) from rbi_faq", Date.class);
        stored.put("readOn", readOn == null ? null : readOn.toLocalDate().toString());
        Map<String, Integer> byKind = new LinkedHashMap<>();
        for (FaqLinkKind k : FaqLinkKind.values()) byKind.put(k.dbValue(), 0);
        jdbc.query("select link_kind, count(*) from faq_link group by 1", rs -> { byKind.put(rs.getString(1), rs.getInt(2)); });
        stored.put("links", byKind);
        s.put("stored", stored);
        return s;
    }

    String indexUrl() { return fetcher.pageUrl(INDEX); }

    /** Always built on the configured base, whatever spelling the index's link has. */
    String pageUrl(String externalId) { return fetcher.pageUrl(INDEX + "?Id=" + externalId); }

    private LocalDate nextAttemptOn() {
        LocalDate last = lastAttemptDay();
        return last == null ? null : last.plusDays(intervalDays);
    }

    LocalDate lastAttemptDay() {
        List<Long> v = jdbc.queryForList("select value from import_cursor where name = ?", Long.class, LAST_DAY);
        return v.isEmpty() ? null : LocalDate.ofEpochDay(v.get(0));
    }

    private void setLastAttemptDay(LocalDate day) {
        jdbc.update("insert into import_cursor(name, value) values (?, ?) on conflict (name) do update set value = excluded.value",
                LAST_DAY, day.toEpochDay());
    }

    private int count(String sql) {
        Integer n = jdbc.queryForObject(sql, Integer.class);
        return n == null ? 0 : n;
    }
}
