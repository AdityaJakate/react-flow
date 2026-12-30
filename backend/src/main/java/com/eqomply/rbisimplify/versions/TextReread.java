package com.eqomply.rbisimplify.versions;

import com.eqomply.rbisimplify.document.*;
import com.eqomply.rbisimplify.ingest.rbi.RbiPageParser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * A new reading of RBI's page of a document whose text came from RBI: a paragraph whose words differ gets a new version
 * (made by import), valid from RBI's "updated as on" date when that is later than the old version, else from today. A
 * paragraph the page newly has is added; one the page no longer has is kept and counted, since a page can drop text
 * by mistake. RBI's earlier text is never overwritten. Runs inside the import's transaction; the caller then brings the
 * stored paragraphs up to date ({@link CurrentText}).
 */
@Service
public class TextReread {
    private final JdbcTemplate jdbc;
    private final ParagraphVersions versions;
    private final Clock clock;

    public TextReread(JdbcTemplate jdbc, ParagraphVersions versions, Clock clock) {
        this.jdbc = jdbc; this.versions = versions; this.clock = clock;
    }

    /** What one reading changed. */
    /**
     * {@code pageBehind}: paragraphs an amendment changed here that RBI's page still shows as before (the page wasn't
     * updated yet), left as the amendment made them.
     */
    public record Result(int changed, int added, int missingOnPage, int pageBehind) {}

    /** True when the document's stored text is RBI's (read from its page or written by amendments), not an editor's. */
    public boolean rbiText(long documentId) {
        Map<String, Object> r = jdbc.queryForMap("""
                select count(*) as total, count(*) filter (where made_by = 'editor' and valid_to is null) as editor
                  from paragraph_version where document_id = ?""", documentId);
        return ((Number) r.get("total")).longValue() > 0 && ((Number) r.get("editor")).longValue() == 0;
    }

    public Result apply(Document d, RbiPageParser.Page page, String url) {
        LocalDate today = LocalDate.now(clock);
        Instant now = clock.instant();
        LocalDate base = d.updatedAsOnDate != null && !d.updatedAsOnDate.isAfter(today) ? d.updatedAsOnDate : today;
        Map<String, List<StoredVersion>> byAddress = ParagraphVersions.byAddress(versions.of(d.id));
        Map<String, Integer> sort = new HashMap<>();
        byAddress.forEach((a, vs) -> sort.put(a, vs.get(vs.size() - 1).sortOrder()));
        // Page chapters to stored chapter codes, by name; a new chapter gets the next code.
        Map<String, String> codeByName = new LinkedHashMap<>();
        Map<String, Integer> chapterSort = new HashMap<>();
        int maxCode = 0, maxSort = -1;
        for (Chapter c : d.chapters) {
            codeByName.putIfAbsent(norm(c.name), c.code);
            chapterSort.put(c.code, c.sortOrder);
            maxSort = Math.max(maxSort, c.sortOrder);
            if (c.code != null && c.code.matches("c\\d+")) maxCode = Math.max(maxCode, Integer.parseInt(c.code.substring(1)));
        }
        int changed = 0, added = 0, behind = 0;
        Set<String> seen = new HashSet<>();
        Set<String> usedCodes = new HashSet<>();
        for (RbiPageParser.Chapter pc : page.chapters()) {
            String code = codeByName.get(norm(pc.name()));
            if (code == null || usedCodes.contains(code)) { code = "c" + (++maxCode); chapterSort.put(code, ++maxSort); }
            usedCodes.add(code);
            List<VersionAddress.Slot> slots = new ArrayList<>();
            for (int i = 0; i < pc.paragraphs().size(); i++) slots.add(new VersionAddress.Slot(pc.paragraphs().get(i).no(), i + 1));
            List<String> addresses = VersionAddress.ofChapter(code, slots);
            String previous = null;
            for (int i = 0; i < addresses.size(); i++) {
                String address = addresses.get(i);
                RbiPageParser.Para pp = pc.paragraphs().get(i);
                seen.add(address);
                List<StoredVersion> vs = byAddress.getOrDefault(address, List.of());
                List<VersionTimeline.Version> line = vs.stream().map(StoredVersion::timeline).toList();
                StoredVersion cur = vs.stream().filter(v -> v.validOn(today)).findFirst().orElse(null);
                if (cur != null) {
                    if (!VersionTimeline.sameText(cur.body(), pp.body()) && pageBehind(cur, vs, pp.body(), d.updatedAsOnDate)) {
                        behind++;
                    } else if (!VersionTimeline.sameText(cur.body(), pp.body())) {
                        LocalDate from = base.isBefore(cur.validFrom()) ? cur.validFrom() : base;
                        versions.write(d.id, VersionTimeline.change(line, from, pp.body(), StoredVersion.IMPORT),
                                ParagraphVersions.Placing.of(cur).withHeading(trim(pp.heading(), 300)).from(url, now));
                        changed++;
                    }
                } else if (vs.isEmpty()) {
                    // A number with no version at all is new on the page. One that has versions but none today was
                    // deleted here (or starts later), and a page that still shows it doesn't bring it back.
                    int after = previous == null ? -1 : sort.getOrDefault(previous, -1);
                    versions.makeRoomAfter(d.id, code, after);
                    final int a = after;
                    final String prefix = code + "/";
                    sort.replaceAll((k, v) -> k.startsWith(prefix) && v > a ? v + 1 : v);
                    versions.write(d.id, VersionTimeline.change(line, base, pp.body(), StoredVersion.IMPORT),
                            new ParagraphVersions.Placing(address, code, trim(pc.name(), 300), chapterSort.getOrDefault(code, 0), trim(pp.no(), 60),
                                    trim(pp.heading(), 300), after + 1, null, url, now));
                    sort.put(address, after + 1);
                    added++;
                }
                previous = address;
            }
        }
        int missing = 0;
        for (var e : byAddress.entrySet())
            if (!seen.contains(e.getKey()) && e.getValue().stream().anyMatch(v -> v.validOn(today))) missing++;
        return new Result(changed, added, missing, behind);
    }

    /**
     * True when an amendment made today's text and RBI's page still shows the text before it, or says it was updated
     * before the amendment took effect: the page hasn't caught up, so it doesn't undo the amendment.
     */
    static boolean pageBehind(StoredVersion cur, List<StoredVersion> versions, String pageBody, LocalDate pageUpdatedOn) {
        if (cur.amendmentCode() == null) return false;
        if (pageUpdatedOn != null && pageUpdatedOn.isBefore(cur.validFrom())) return true;
        LocalDate dayBefore = cur.validFrom().minusDays(1);
        for (StoredVersion v : versions) if (v.validOn(dayBefore) && VersionTimeline.sameText(v.body(), pageBody)) return true;
        return false;
    }

    private static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
    }

    private static String trim(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
