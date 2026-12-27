package com.eqomply.rbisimplify.crosswalk;

import com.eqomply.rbisimplify.crosswalk.CrosswalkDtos.Destination;
import com.eqomply.rbisimplify.crosswalk.CrosswalkDtos.Result;
import com.eqomply.rbisimplify.crosswalk.CrosswalkDtos.Row;
import com.eqomply.rbisimplify.crosswalk.CrosswalkDtos.SourceSummary;
import com.eqomply.rbisimplify.document.ComputedStatus;
import com.eqomply.rbisimplify.document.DocumentStatusService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * "Where did this circular go?": rows of circular_crosswalk whose title or reference number match the words asked for.
 * A circular on RBI's withdrawn list that also has a row with a destination (the same reference number) is shown once
 * per destination, marked as on the list; its bare list row is shown only when no destination is known.
 */
@Service
public class CrosswalkService {
    public static final int DEFAULT_LIMIT = 50;
    public static final int MAX_LIMIT = 200;
    /** Reference-number search needs this many letters and digits, so "kyc" is a word search only. */
    static final int MIN_REF_KEY = 4;

    private static final String MATCHES = """
            with q as (select websearch_to_tsquery('english', ?) as tq, ?::text as key)
            select cw.id, cw.old_ref_no, cw.old_date, cw.old_title, cw.old_department, cw.source, cw.source_url, cw.read_on, cw.to_para,
                   coalesce(cw.withdrawn_list_section, l.withdrawn_list_section) as list_section,
                   d.id as doc_id, d.code, d.doc_type, d.title, d.ref_no, d.issued_on,
                   (l.id is not null) as on_list,
                   count(*) over () as total
              from circular_crosswalk cw
              cross join q
              left join document d on d.id = cw.to_document_id and d.published
              left join lateral (select w.id, w.withdrawn_list_section from circular_crosswalk w
                                  where w.source = 'withdrawn_list' and cw.ref_key <> '' and w.ref_key = cw.ref_key
                                  order by w.id limit 1) l on true
             where (cw.search_vector @@ q.tq or (length(q.key) >= %d and cw.ref_key like '%%' || q.key || '%%'))
               and not (cw.source = 'withdrawn_list' and cw.ref_key <> '' and exists (
                        select 1 from circular_crosswalk o join document od on od.id = o.to_document_id and od.published
                         where o.source <> 'withdrawn_list' and o.ref_key = cw.ref_key))
             order by ts_rank(cw.search_vector, q.tq) desc, cw.old_date desc nulls last, cw.id
             limit ?""".formatted(MIN_REF_KEY);

    private final JdbcTemplate jdbc;
    private final DocumentStatusService statuses;

    public CrosswalkService(JdbcTemplate jdbc, DocumentStatusService statuses) {
        this.jdbc = jdbc; this.statuses = statuses;
    }

    /**
     * @param q     a reference number (any part, spacing ignored) or words of the title; blank gives no rows
     * @param limit 1 to {@value #MAX_LIMIT}
     * @throws IllegalArgumentException for a limit out of range (a 400)
     */
    public Result search(String q, int limit) {
        if (limit < 1 || limit > MAX_LIMIT) throw new IllegalArgumentException("limit must be from 1 to " + MAX_LIMIT + ".");
        String query = q == null ? "" : q.strip();
        List<SourceSummary> sources = sources();
        if (query.isEmpty()) return new Result(query, 0, limit, List.of(), sources);
        Map<Long, ComputedStatus> byId = statuses.all().byId();
        int[] total = {0};
        List<Row> rows = jdbc.query(MATCHES, (rs, i) -> {
            total[0] = rs.getInt("total");
            return row(rs, byId);
        }, query, RepealAnnexParser.key(query), limit);
        return new Result(query, total[0], limit, rows, sources);
    }

    private Row row(ResultSet rs, Map<Long, ComputedStatus> byId) throws SQLException {
        CrosswalkSource source = CrosswalkSource.fromDb(rs.getString("source"));
        long docId = rs.getLong("doc_id");
        Destination to = rs.wasNull() ? null : destination(rs, byId.get(docId));
        boolean onList = source == CrosswalkSource.WITHDRAWN_LIST || rs.getBoolean("on_list");
        return new Row(rs.getLong("id"), rs.getString("old_ref_no"), date(rs, "old_date"), rs.getString("old_title"),
                source.dbValue(), source.label(), rs.getString("source_url"), date(rs, "read_on"), to,
                rs.getString("to_para"), onList, onList ? rs.getString("list_section") : null, rs.getString("old_department"));
    }

    private static Destination destination(ResultSet rs, ComputedStatus status) throws SQLException {
        return new Destination(rs.getString("code"), rs.getString("doc_type"), rs.getString("title"), rs.getString("ref_no"),
                date(rs, "issued_on"), status == null ? null : status.label(), status == null ? null : status.kind(),
                status != null && status.live());
    }

    /** Every source, in the page's order, with how many rows it holds and when it was last read. */
    private List<SourceSummary> sources() {
        record Count(int rows, LocalDate readOn, String url) {}
        Map<String, Count> counts = new HashMap<>();
        jdbc.query("""
                select source, count(*), max(read_on),
                       case when count(distinct source_url) = 1 then min(source_url) end
                  from circular_crosswalk group by source""",
                rs -> { counts.put(rs.getString(1), new Count(rs.getInt(2), date(rs, 3), rs.getString(4))); });
        List<SourceSummary> out = new ArrayList<>();
        for (CrosswalkSource s : CrosswalkSource.values()) {
            Count c = counts.getOrDefault(s.dbValue(), new Count(0, null, null));
            String url = s == CrosswalkSource.WITHDRAWN_LIST ? c.url() : null;
            out.add(new SourceSummary(s.dbValue(), s.label(), c.rows(), url, c.readOn()));
        }
        return out;
    }

    private static LocalDate date(ResultSet rs, String column) throws SQLException {
        Date d = rs.getDate(column);
        return d == null ? null : d.toLocalDate();
    }

    private static LocalDate date(ResultSet rs, int column) throws SQLException {
        Date d = rs.getDate(column);
        return d == null ? null : d.toLocalDate();
    }
}
