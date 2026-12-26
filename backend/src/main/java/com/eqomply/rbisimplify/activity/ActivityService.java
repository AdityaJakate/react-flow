package com.eqomply.rbisimplify.activity;

import com.eqomply.rbisimplify.activity.ActivityDtos.ActivityReport;
import com.eqomply.rbisimplify.activity.ActivityDtos.ActivityRequest;
import com.eqomply.rbisimplify.activity.ActivityDtos.DocumentClicks;
import com.eqomply.rbisimplify.activity.ActivityDtos.TabClicks;
import com.eqomply.rbisimplify.common.NotFoundException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Keeps daily totals of what visitors open, for editors. Plain SQL rather than JPA, because adding to a total is
 * one upsert, which stays correct when two people click at the same moment.
 */
@Service
public class ActivityService {
    // The day is India's, the same day the browser uses to decide whether this is someone's first open today.
    private static final String TODAY = "(now() at time zone 'Asia/Kolkata')::date";

    // Selecting from document means an unknown code inserts nothing, so made-up codes never become rows.
    private static final String ADD = """
            insert into activity_count (day, document_code, action, detail, clicks, people)
            select %s, code, :action, :detail, 1, :people
              from document where code = :code
            on conflict (day, document_code, action, detail)
            do update set clicks = activity_count.clicks + 1, people = activity_count.people + excluded.people
            """.formatted(TODAY);

    // A left join keeps a deleted document's totals; its code then stands in for the title.
    private static final String DOCUMENTS = """
            select a.document_code,
                   coalesce(d.short_title, d.title, a.document_code) as title,
                   d.doc_type as type,
                   coalesce(sum(a.people) filter (where a.action = 'OPEN_DOCUMENT'), 0) as people,
                   coalesce(sum(a.clicks) filter (where a.action = 'OPEN_DOCUMENT'), 0) as opens,
                   coalesce(sum(a.clicks) filter (where a.action = 'OPEN_RBI'), 0) as rbi_clicks
              from activity_count a
              left join document d on d.code = a.document_code
             where a.day > %s - :days and a.action in ('OPEN_DOCUMENT', 'OPEN_RBI')
             group by a.document_code, d.short_title, d.title, d.doc_type
             order by people desc, opens desc, title
            """.formatted(TODAY);

    private static final String TABS = """
            select detail as tab, sum(clicks) as clicks
              from activity_count
             where day > %s - :days and action = 'OPEN_TAB'
             group by detail
             order by clicks desc, tab
            """.formatted(TODAY);

    private final NamedParameterJdbcTemplate jdbc;

    public ActivityService(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    public void count(ActivityRequest r) {
        boolean tab = r.action() == ActivityAction.OPEN_TAB;
        if (tab && (r.tab() == null || r.tab().isBlank())) throw new IllegalArgumentException("OPEN_TAB needs a tab");
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("action", r.action().name())
                .addValue("detail", tab ? r.tab() : "")
                // Only an open can be someone's first today; the API doesn't take a browser's word for more.
                .addValue("people", r.action() == ActivityAction.OPEN_DOCUMENT && r.firstToday() ? 1 : 0)
                .addValue("code", r.documentCode());
        if (jdbc.update(ADD, p) == 0) throw new NotFoundException("Document " + r.documentCode());
    }

    /** Totals for today and the days before it, `days` in all. */
    public ActivityReport report(int days) {
        if (days < 1 || days > 365) throw new IllegalArgumentException("days must be 1 to 365");
        MapSqlParameterSource p = new MapSqlParameterSource("days", days);
        var documents = jdbc.query(DOCUMENTS, p, (rs, i) -> new DocumentClicks(rs.getString("document_code"),
                rs.getString("title"), rs.getString("type"), rs.getLong("people"), rs.getLong("opens"), rs.getLong("rbi_clicks")));
        var tabs = jdbc.query(TABS, p, (rs, i) -> new TabClicks(rs.getString("tab"), rs.getLong("clicks")));
        return new ActivityReport(documents, tabs);
    }
}
