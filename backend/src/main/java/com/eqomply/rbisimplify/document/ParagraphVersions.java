package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.obligation.QuoteSpan;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * Reads and writes paragraph_version, and keeps each document's stored paragraphs (paragraph.body, the fast path) the
 * text valid today. Callers run inside their own transaction. Versions are never changed but to set the day they end
 * ({@code valid_to}, {@code closed_by}) and the paragraph they belong to.
 */
@Service
public class ParagraphVersions {
    private final JdbcTemplate jdbc;

    public ParagraphVersions(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private static final String ADDRESSED = """
            with addressed as (
              select p.id, p.document_id, c.code as chapter_code, c.name as chapter_name, c.sort_order as chapter_sort,
                     p.no, p.heading, p.body, p.sort_order, d.source_url, d.text_fetched_at,
                     coalesce(d.issued_on, d.effective_on, d.created_at::date, current_date) as valid_from,
                     case when d.text_status = 'Loaded' then 'import' else 'editor' end as made_by,
                     left(c.code || '/' || coalesce(nullif(btrim(p.no), ''), '#p' || p.sort_order)
                          || case when row_number() over (partition by p.document_id, c.code,
                                       lower(coalesce(nullif(btrim(p.no), ''), '#p' || p.sort_order)) order by c.sort_order, c.id, p.sort_order, p.id) > 1
                                  then '#' || row_number() over (partition by p.document_id, c.code,
                                       lower(coalesce(nullif(btrim(p.no), ''), '#p' || p.sort_order)) order by c.sort_order, c.id, p.sort_order, p.id)
                                  else '' end, 120) as address
                from paragraph p join chapter c on c.id = p.chapter_id join document d on d.id = p.document_id
               where (?::bigint is null or p.document_id = ?::bigint))
            """;

    /**
     * Gives every stored paragraph that has no version its first one, as V67's backfill did: a paragraph stored after
     * the migration (a new document read from RBI, the seed, an editor's text). An open version at the same address
     * whose paragraph went is linked to the paragraph again instead. {@code documentId} null: every document.
     *
     * @return how many versions were created
     */
    public int ensure(Long documentId) {
        jdbc.update(ADDRESSED + """
                update paragraph_version v set paragraph_id = a.id
                  from addressed a
                 where v.document_id = a.document_id and v.address = a.address and v.valid_to is null and v.paragraph_id is null
                   and not exists (select 1 from paragraph_version x where x.paragraph_id = a.id)""", documentId, documentId);
        return jdbc.update(ADDRESSED + """
                insert into paragraph_version (document_id, paragraph_id, address, chapter_code, chapter_name, chapter_sort, no, heading,
                                               body, sha, sort_order, source_url, fetched_at, valid_from, made_by)
                select a.document_id, a.id, a.address, a.chapter_code, a.chapter_name, a.chapter_sort, a.no, a.heading, a.body,
                       case when a.body is null then null else encode(sha256(convert_to(a.body, 'UTF8')), 'hex') end,
                       a.sort_order, a.source_url, a.text_fetched_at, a.valid_from, a.made_by
                  from addressed a
                 where not exists (select 1 from paragraph_version v where v.paragraph_id = a.id)
                   and not exists (select 1 from paragraph_version v where v.document_id = a.document_id and v.address = a.address
                                                                     and v.valid_to is null)""", documentId, documentId);
    }

    private static final String COLUMNS = "id, document_id, paragraph_id, address, chapter_code, chapter_name, chapter_sort, no, heading, "
            + "body, sha, sort_order, source_url, fetched_at, valid_from, valid_to, made_by, closed_by";

    /** Every version of the document, in reading order (chapter, place, start). */
    public List<StoredVersion> of(long documentId) {
        return jdbc.query("select " + COLUMNS + " from paragraph_version where document_id = ? order by chapter_sort, sort_order, valid_from, id",
                ParagraphVersions::row, documentId);
    }

    /**
     * Every version of the document without its text (body null): who made each and when, for today's view, which
     * shows the stored paragraphs' own text and needs only the dates.
     */
    public List<StoredVersion> headers(long documentId) {
        return jdbc.query("select " + COLUMNS.replace("body, ", "null as body, ")
                        + " from paragraph_version where document_id = ? order by chapter_sort, sort_order, valid_from, id",
                ParagraphVersions::row, documentId);
    }

    /** Every version of one paragraph, oldest first. */
    public List<StoredVersion> of(long documentId, String address) {
        return jdbc.query("select " + COLUMNS + " from paragraph_version where document_id = ? and address = ? order by valid_from, id",
                ParagraphVersions::row, documentId, address);
    }

    /** The versions by address, each paragraph's versions oldest first, addresses in reading order. */
    public static Map<String, List<StoredVersion>> byAddress(List<StoredVersion> versions) {
        Map<String, List<StoredVersion>> out = new LinkedHashMap<>();
        for (StoredVersion v : versions) out.computeIfAbsent(v.address(), k -> new ArrayList<>()).add(v);
        out.values().forEach(l -> l.sort(Comparator.comparing(StoredVersion::validFrom).thenComparing(StoredVersion::id)));
        return out;
    }

    /** What a new version holds besides its text and days. */
    public record Placing(String address, String chapterCode, String chapterName, int chapterSort, String no, String heading,
                          int sortOrder, Long paragraphId, String sourceUrl, Instant fetchedAt) {
        public static Placing of(StoredVersion v) {
            return new Placing(v.address(), v.chapterCode(), v.chapterName(), v.chapterSort(), v.no(), v.heading(), v.sortOrder(),
                    v.paragraphId(), v.sourceUrl(), v.fetchedAt());
        }

        public Placing withHeading(String h) {
            return new Placing(address, chapterCode, chapterName, chapterSort, no, h, sortOrder, paragraphId, sourceUrl, fetchedAt);
        }

        public Placing from(String url, Instant at) {
            return new Placing(address, chapterCode, chapterName, chapterSort, no, heading, sortOrder, paragraphId, url, at);
        }
    }

    /** Writes a plan of {@link VersionTimeline#change}: ends the covering version and adds the new one. @return versions added */
    public int write(long documentId, VersionTimeline.Plan plan, Placing placing) {
        if (!plan.writes()) return 0;
        if (plan.close() != null)
            jdbc.update("update paragraph_version set valid_to = ?, closed_by = ? where id = ? and document_id = ?",
                    Date.valueOf(plan.closeOn()), plan.closedBy(), plan.close().id(), documentId);
        if (plan.open() == null) return 0;
        VersionTimeline.Version o = plan.open();
        jdbc.update("""
                insert into paragraph_version (document_id, paragraph_id, address, chapter_code, chapter_name, chapter_sort, no, heading,
                                               body, sha, sort_order, source_url, fetched_at, valid_from, valid_to, made_by)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                documentId, placing.paragraphId(), placing.address(), placing.chapterCode(), placing.chapterName(), placing.chapterSort(),
                placing.no(), placing.heading(), o.body(), o.body() == null ? null : QuoteSpan.sha(o.body()), placing.sortOrder(),
                placing.sourceUrl(), placing.fetchedAt() == null ? null : Timestamp.from(placing.fetchedAt()),
                Date.valueOf(o.validFrom()), o.validTo() == null ? null : Date.valueOf(o.validTo()), o.madeBy());
        return 1;
    }

    /** Makes room after place {@code sortOrder} of a chapter, in its versions and its stored paragraphs, for an inserted one. */
    public void makeRoomAfter(long documentId, String chapterCode, int sortOrder) {
        jdbc.update("update paragraph_version set sort_order = sort_order + 1 where document_id = ? and chapter_code = ? and sort_order > ?",
                documentId, chapterCode, sortOrder);
        jdbc.update("""
                update paragraph p set sort_order = p.sort_order + 1 from chapter c
                 where c.id = p.chapter_id and p.document_id = ? and c.code = ? and p.sort_order > ?""", documentId, chapterCode, sortOrder);
    }

    /** Documents with a version that started or ended in the {@code days} days up to {@code today}: their current text may be due a change. */
    public List<Long> documentsWithChangesAround(LocalDate today, int days) {
        Date from = Date.valueOf(today.minusDays(days)), to = Date.valueOf(today);
        return jdbc.queryForList("""
                select distinct document_id from paragraph_version
                 where (valid_from > ? and valid_from <= ?) or (valid_to > ? and valid_to <= ?)
                 order by document_id""", Long.class, from, to, from, to);
    }

    /** True when the document has any version. */
    public boolean has(long documentId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("select exists (select 1 from paragraph_version where document_id = ?)", Boolean.class, documentId));
    }

    /** One stored paragraph, as the sync compares it with its version. */
    private record Current(long id, long chapterId, String chapterCode, String no, String heading, String body, int sortOrder) {}

    /** What {@link #syncCurrent} changed in the stored paragraphs. {@code cause}: who made the change ("import", "amendment:x"). */
    public record Synced(ParagraphVersionsChanged.Change change, String cause, Long paragraphId) {}

    /**
     * Makes the document's stored paragraphs the text valid on {@code today}: a paragraph whose version changed takes the
     * new text, a paragraph inserted by a version now in force is stored, and a paragraph whose last version ended (and
     * none followed) is removed. A paragraph whose versions all start later is left as it is. Safe to run again.
     */
    public List<Synced> syncCurrent(long documentId, LocalDate today) {
        ensure(documentId); // a paragraph stored again (its old versions orphaned) is linked to them, not stored twice
        Map<String, List<StoredVersion>> versions = byAddress(of(documentId));
        if (versions.isEmpty()) return List.of();
        Map<Long, Current> byId = new LinkedHashMap<>();
        jdbc.query("""
                select p.id, p.chapter_id, c.code, p.no, p.heading, p.body, p.sort_order
                  from paragraph p join chapter c on c.id = p.chapter_id where p.document_id = ?""",
                rs -> { byId.put(rs.getLong(1), new Current(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getString(6), rs.getInt(7))); }, documentId);
        List<Synced> out = new ArrayList<>();
        for (var e : versions.entrySet()) {
            List<StoredVersion> vs = e.getValue();
            StoredVersion now = null;
            for (StoredVersion v : vs) if (v.validOn(today)) now = v;
            Current p = null;
            if (now != null && now.paragraphId() != null) p = byId.get(now.paragraphId());
            if (p == null) for (StoredVersion v : vs) if (v.paragraphId() != null && byId.containsKey(v.paragraphId())) p = byId.get(v.paragraphId());
            if (now != null) {
                if (p != null) {
                    boolean textChanged = !Objects.equals(p.body(), now.body());
                    if (textChanged || !Objects.equals(p.heading(), now.heading()) || p.sortOrder() != now.sortOrder())
                        jdbc.update("update paragraph set body = ?, heading = ?, sort_order = ? where id = ?", now.body(), now.heading(),
                                now.sortOrder(), p.id());
                    if (!Objects.equals(now.paragraphId(), p.id()))
                        jdbc.update("update paragraph_version set paragraph_id = ? where id = ?", p.id(), now.id());
                    if (textChanged) out.add(new Synced(new ParagraphVersionsChanged.Change(e.getKey(), now.no(),
                            ParagraphVersionsChanged.Change.CHANGED, now.validFrom()), now.madeBy(), p.id()));
                } else {
                    long id = insertParagraph(documentId, now);
                    out.add(new Synced(new ParagraphVersionsChanged.Change(e.getKey(), now.no(), ParagraphVersionsChanged.Change.INSERTED,
                            now.validFrom()), now.madeBy(), id));
                }
            } else if (p != null) {
                StoredVersion ended = null;
                for (StoredVersion v : vs) if (!v.empty() && v.validTo() != null && !v.validTo().isAfter(today)) ended = v;
                if (ended == null) continue; // not yet in force: its document says when
                jdbc.update("delete from paragraph where id = ?", p.id());
                out.add(new Synced(new ParagraphVersionsChanged.Change(e.getKey(), ended.no(), ParagraphVersionsChanged.Change.DELETED,
                        ended.validTo()), ended.closedBy() == null ? StoredVersion.IMPORT : ended.closedBy(), p.id()));
            }
        }
        return out;
    }

    private long insertParagraph(long documentId, StoredVersion v) {
        List<Long> chapter = jdbc.queryForList("select id from chapter where document_id = ? and code = ?", Long.class, documentId, v.chapterCode());
        long chapterId = !chapter.isEmpty() ? chapter.get(0) : Objects.requireNonNull(jdbc.queryForObject(
                "insert into chapter (document_id, code, name, sort_order) values (?, ?, ?, ?) returning id", Long.class,
                documentId, v.chapterCode(), v.chapterName() == null ? "Text" : v.chapterName(), v.chapterSort()));
        Long id = jdbc.queryForObject("""
                insert into paragraph (chapter_id, document_id, no, heading, body, history, refs, sort_order)
                values (?, ?, ?, ?, ?, '[]'::jsonb, '[]'::jsonb, ?) returning id""", Long.class,
                chapterId, documentId, v.no() == null ? "" : v.no(), v.heading(), v.body(), v.sortOrder());
        jdbc.update("update paragraph_version set paragraph_id = ? where id = ?", id, v.id());
        return Objects.requireNonNull(id);
    }

    private static StoredVersion row(ResultSet rs, int i) throws SQLException {
        long p = rs.getLong("paragraph_id");
        Long paragraphId = rs.wasNull() ? null : p;
        Timestamp fetched = rs.getTimestamp("fetched_at");
        Date to = rs.getDate("valid_to");
        return new StoredVersion(rs.getLong("id"), rs.getLong("document_id"), paragraphId, rs.getString("address"),
                rs.getString("chapter_code"), rs.getString("chapter_name"), rs.getInt("chapter_sort"), rs.getString("no"),
                rs.getString("heading"), rs.getString("body"), rs.getString("sha"), rs.getInt("sort_order"), rs.getString("source_url"),
                fetched == null ? null : fetched.toInstant(), rs.getDate("valid_from").toLocalDate(), to == null ? null : to.toLocalDate(),
                rs.getString("made_by"), rs.getString("closed_by"));
    }
}
