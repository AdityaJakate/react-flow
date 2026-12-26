package com.eqomply.rbisimplify.crosswalk;

import com.eqomply.rbisimplify.ingest.rbi.RbiImportStep;
import com.eqomply.rbisimplify.ingest.rbi.RbiPageFetcher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Date;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Keeps the rows of RBI's list of withdrawn circulars in circular_crosswalk (source withdrawn_list): reads the one
 * list page through the RBI import's polite fetcher, parses it ({@link WithdrawnListParser}) and brings each section's
 * stored rows in line with it. A row is the same row when its section, circular number, date and title match; its
 * S No., link and department are then updated in place, so its id stays. A stored row no longer on RBI's list is
 * removed, unless the section read back less than half of what is stored, which looks like a cut page rather than RBI
 * removing rows. Rows from Master Directions (md_annex) and editors' rows are never touched.
 * <p>
 * It runs as a step of the nightly RBI import, after the document pass, so the same switch (app.rbi-import.enabled)
 * governs it; it reads RBI at most once a day (India time), counted from the last attempt, even across restarts.
 */
@Component
public class WithdrawnListImporter implements RbiImportStep {
    private static final Logger log = LoggerFactory.getLogger(WithdrawnListImporter.class);

    static final String PAGE = "NotificationUserWithdrawnCircular.aspx";
    /** import_cursor row holding the day (epoch day, India time) of the last attempt. */
    static final String LAST_DAY = "crosswalk-withdrawn-list-day";
    /** The page is several megabytes (all three sections are in its HTML), so it gets longer than an ordinary page. */
    static final Duration PAGE_TIMEOUT = Duration.ofMinutes(3);
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final String SOURCE = CrosswalkSource.WITHDRAWN_LIST.dbValue();

    private final RbiPageFetcher fetcher;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Clock clock;
    private volatile Map<String, Object> lastRun;

    public WithdrawnListImporter(RbiPageFetcher fetcher, JdbcTemplate jdbc, TransactionTemplate tx, Clock clock) {
        this.fetcher = fetcher; this.jdbc = jdbc; this.tx = tx; this.clock = clock;
    }

    /** What one section's sync did. {@code removalHeld} is true when stale rows were kept because the read looked cut. */
    public record SectionCounts(int read, int added, int updated, int unchanged, int removed, int duplicates,
                                int skippedTooLong, boolean removalHeld) {}

    @Override
    public String key() { return "withdrawnList"; }

    @Override
    public Map<String, Object> run() {
        LocalDate today = LocalDate.now(clock.withZone(INDIA));
        LocalDate last = lastAttemptDay();
        if (today.equals(last)) return Map.of("skipped", "RBI's list was already read today", "readOn", today.toString());
        setLastAttemptDay(today);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("startedAt", Instant.now(clock).toString());
        String url = pageUrl();
        try {
            fetcher.pause();
            List<WithdrawnCircular> rows = WithdrawnListParser.parse(fetcher.fetch(url, PAGE_TIMEOUT), url);
            if (rows.isEmpty()) throw new IllegalStateException("no list of withdrawn circulars found on " + url);
            Map<WithdrawnListSection, SectionCounts> counts = store(rows, url, today);
            Map<String, Object> bySection = new LinkedHashMap<>();
            counts.forEach((s, c) -> bySection.put(s.stored(), c));
            result.put("sections", bySection);
            List<String> missing = new ArrayList<>();
            for (WithdrawnListSection s : WithdrawnListSection.values()) if (!counts.containsKey(s)) missing.add(s.stored());
            if (!missing.isEmpty()) result.put("sectionsNotOnPage", missing);
            log.info("RBI withdrawn list read: {}{}", bySection, missing.isEmpty() ? "" : "; not on the page: " + missing);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            result.put("error", "interrupted");
        } catch (Exception e) {
            String why = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            log.warn("RBI withdrawn list not read: {}", why);
            result.put("error", why);
        }
        result.put("finishedAt", Instant.now(clock).toString());
        lastRun = result;
        return result;
    }

    @Override
    public Map<String, Object> status() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("pageUrl", pageUrl());
        LocalDate last = lastAttemptDay();
        s.put("lastAttemptOn", last == null ? null : last.toString());
        s.put("lastRun", lastRun);
        List<Map<String, Object>> stored = new ArrayList<>();
        jdbc.query("""
                select withdrawn_list_section, count(*) n, max(read_on) read_on from circular_crosswalk
                 where source = ? group by 1 order by 1""",
                rs -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("section", rs.getString(1));
                    row.put("rows", rs.getLong(2));
                    Date readOn = rs.getDate(3);
                    row.put("readOn", readOn == null ? null : readOn.toLocalDate().toString());
                    stored.add(row);
                }, SOURCE);
        s.put("stored", stored);
        return s;
    }

    String pageUrl() { return fetcher.pageUrl(PAGE); }

    /** Brings each section that the page holds in line with it, one transaction per section. */
    Map<WithdrawnListSection, SectionCounts> store(List<WithdrawnCircular> rows, String sourceUrl, LocalDate readOn) {
        Map<WithdrawnListSection, List<WithdrawnCircular>> bySection = new EnumMap<>(WithdrawnListSection.class);
        for (WithdrawnCircular r : rows) bySection.computeIfAbsent(r.section(), k -> new ArrayList<>()).add(r);
        Map<WithdrawnListSection, SectionCounts> out = new EnumMap<>(WithdrawnListSection.class);
        bySection.forEach((section, list) -> out.put(section, tx.execute(s -> sync(section, list, sourceUrl, readOn))));
        return out;
    }

    /** A stored withdrawn-list row, with the fields that may change in place. */
    private record Stored(long id, Integer serial, String url, String department, Long linkId) {}

    private SectionCounts sync(WithdrawnListSection section, List<WithdrawnCircular> rows, String sourceUrl, LocalDate readOn) {
        Map<String, Stored> stored = new LinkedHashMap<>();
        jdbc.query("""
                select id, old_ref_no, old_title, old_date, list_serial, old_url, old_department, old_link_id
                  from circular_crosswalk where source = ? and withdrawn_list_section = ? order by id""",
                rs -> {
                    Date d = rs.getDate("old_date");
                    String key = rowKey(rs.getString("old_ref_no"), rs.getString("old_title"), d == null ? null : d.toLocalDate());
                    stored.putIfAbsent(key, new Stored(rs.getLong("id"), (Integer) rs.getObject("list_serial"), rs.getString("old_url"),
                            rs.getString("old_department"), rs.getObject("old_link_id") == null ? null : rs.getLong("old_link_id")));
                }, SOURCE, section.stored());
        int storedBefore = jdbc.queryForObject("select count(*) from circular_crosswalk where source = ? and withdrawn_list_section = ?",
                Integer.class, SOURCE, section.stored());

        Set<String> seen = new HashSet<>();
        Set<Long> kept = new HashSet<>();
        List<Object[]> inserts = new ArrayList<>(), updates = new ArrayList<>(), touches = new ArrayList<>();
        int duplicates = 0, tooLong = 0;
        Date read = Date.valueOf(readOn);
        for (WithdrawnCircular r : rows) {
            if (!fits(r)) { tooLong++; log.warn("Withdrawn list row too long to store, skipped: {} {}", r.refNo(), r.serial()); continue; }
            String key = rowKey(r.refNo(), r.title(), r.date());
            if (!seen.add(key)) { duplicates++; continue; }
            Stored old = stored.get(key);
            if (old == null) {
                inserts.add(new Object[]{r.refNo(), r.title(), r.date() == null ? null : Date.valueOf(r.date()), r.url(), section.stored(),
                        r.serial(), r.department(), r.linkId(), SOURCE, sourceUrl, read});
                continue;
            }
            kept.add(old.id());
            if (Objects.equals(old.serial(), r.serial()) && Objects.equals(old.url(), r.url())
                    && Objects.equals(old.department(), r.department()) && Objects.equals(old.linkId(), r.linkId())) {
                touches.add(new Object[]{sourceUrl, read, old.id()});
            } else {
                updates.add(new Object[]{r.serial(), r.url(), r.department(), r.linkId(), sourceUrl, read, old.id()});
            }
        }
        jdbc.batchUpdate("""
                insert into circular_crosswalk (old_ref_no, old_title, old_date, old_url, withdrawn_list_section, list_serial,
                                                old_department, old_link_id, source, source_url, read_on)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""", inserts);
        jdbc.batchUpdate("""
                update circular_crosswalk set list_serial = ?, old_url = ?, old_department = ?, old_link_id = ?, source_url = ?, read_on = ?
                 where id = ?""", updates);
        jdbc.batchUpdate("update circular_crosswalk set source_url = ?, read_on = ? where id = ?", touches);

        int matched = updates.size() + touches.size();
        int stale = storedBefore - matched;
        boolean hold = stale > 0 && 2 * seen.size() < storedBefore;
        int removed = 0;
        if (stale > 0 && !hold) {
            List<Long> keep = new ArrayList<>(kept);
            removed = keep.isEmpty()
                    ? jdbc.update("delete from circular_crosswalk where source = ? and withdrawn_list_section = ?", SOURCE, section.stored())
                    : jdbc.update("delete from circular_crosswalk where source = ? and withdrawn_list_section = ? and id <> all (?)",
                            ps -> {
                                ps.setString(1, SOURCE);
                                ps.setString(2, section.stored());
                                ps.setArray(3, ps.getConnection().createArrayOf("bigint", keep.toArray()));
                            });
        }
        if (hold) log.warn("Withdrawn list, {}: read {} rows but {} are stored; kept the {} not read", section.stored(), seen.size(), storedBefore, stale);
        return new SectionCounts(rows.size(), inserts.size(), updates.size(), touches.size(), removed, duplicates, tooLong, hold);
    }

    /** The same circular on the list: section aside, its number, date and title, ignoring case, spaces and punctuation. */
    static String rowKey(String refNo, String title, LocalDate date) {
        return letters(refNo) + "|" + (date == null ? "" : date) + "|" + letters(title);
    }

    private static String letters(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /** RBI's text is stored unchanged or not at all, so a value longer than its column skips the row. */
    private static boolean fits(WithdrawnCircular r) {
        return (r.refNo() == null || r.refNo().length() <= 200) && (r.url() == null || r.url().length() <= 500)
                && (r.department() == null || r.department().length() <= 120);
    }

    LocalDate lastAttemptDay() {
        List<Long> v = jdbc.queryForList("select value from import_cursor where name = ?", Long.class, LAST_DAY);
        return v.isEmpty() ? null : LocalDate.ofEpochDay(v.get(0));
    }

    private void setLastAttemptDay(LocalDate day) {
        jdbc.update("insert into import_cursor(name, value) values (?, ?) on conflict (name) do update set value = excluded.value",
                LAST_DAY, day.toEpochDay());
    }
}
