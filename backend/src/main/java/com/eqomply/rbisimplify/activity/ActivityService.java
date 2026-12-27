package com.eqomply.rbisimplify.activity;

import com.eqomply.rbisimplify.activity.ActivityDtos.ActivityReport;
import com.eqomply.rbisimplify.activity.ActivityDtos.ActivityRequest;
import com.eqomply.rbisimplify.activity.ActivityDtos.DocumentClicks;
import com.eqomply.rbisimplify.activity.ActivityDtos.EntityTypeClicks;
import com.eqomply.rbisimplify.activity.ActivityDtos.EntityTypeRow;
import com.eqomply.rbisimplify.activity.ActivityDtos.TabClicks;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.entitytype.EntityTypeRepository;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Keeps daily totals of what visitors open, for editors. Plain SQL rather than JPA, because adding to a total is
 * one upsert, which stays correct when two people click at the same moment. Totals are also kept per entity type the
 * visitor picked in their own browser (decision 0006); '' stands for "not picked".
 */
@Service
public class ActivityService {
    /** {@code days} for every day there is. */
    public static final int ALL_TIME = 0;
    static final int MAX_DAYS = 365;
    /** The entity type filter for visitors who haven't picked one. */
    public static final String NOT_PICKED = "none";
    static final String NOT_PICKED_NAME = "Not picked yet";
    /** The periods of the by-entity-type table: today, 7, 30 and 90 days, and all time. */
    static final List<Integer> PERIODS = List.of(1, 7, 30, 90, ALL_TIME);

    // The day is India's, the same day the browser uses to decide whether this is someone's first open today.
    private static final String TODAY = "(now() at time zone 'Asia/Kolkata')::date";

    // Selecting from document means an unknown code inserts nothing, so made-up codes never become rows. The entity
    // type is kept only when it is one of ours, inside the same statement; anything else counts as not picked.
    private static final String ADD = """
            insert into activity_count (day, document_code, action, detail, entity_type, clicks, people)
            select %s, d.code, :action, :detail, coalesce((select t.code from entity_type t where t.code = :entityType), ''), 1, :people
              from document d where d.code = :code
            on conflict (day, document_code, action, detail, entity_type)
            do update set clicks = activity_count.clicks + 1, people = activity_count.people + excluded.people
            """.formatted(TODAY);

    // A left join keeps a deleted document's totals; its code then stands in for the title. %s: the period and type filter.
    private static final String DOCUMENTS = """
            select a.document_code,
                   coalesce(d.short_title, d.title, a.document_code) as title,
                   d.doc_type as type,
                   coalesce(sum(a.people) filter (where a.action = 'OPEN_DOCUMENT'), 0) as people,
                   coalesce(sum(a.clicks) filter (where a.action = 'OPEN_DOCUMENT'), 0) as opens,
                   coalesce(sum(a.clicks) filter (where a.action = 'OPEN_RBI'), 0) as rbi_clicks
              from activity_count a
              left join document d on d.code = a.document_code
             where a.action in ('OPEN_DOCUMENT', 'OPEN_RBI')%s
             group by a.document_code, d.short_title, d.title, d.doc_type
             order by people desc, opens desc, title
            """;

    private static final String TABS = """
            select a.detail as tab, sum(a.clicks) as clicks
              from activity_count a
             where a.action = 'OPEN_TAB'%s
             group by a.detail
             order by clicks desc, tab
            """;

    // One row per entity type with people, opens or clicks to RBI above 0 over all time (a type with only tab clicks
    // is left out, as the table shows none of them); %s: the people, opens and RBI click columns of every period. Most
    // people of all time first; on a tie, "not picked" after the types, then by name.
    private static final String ENTITY_TYPES = """
            select a.entity_type, t.name, %s
              from activity_count a
              left join entity_type t on t.code = a.entity_type
             where a.action in ('OPEN_DOCUMENT', 'OPEN_RBI')
             group by a.entity_type, t.name
            having sum(a.clicks) > 0 or sum(a.people) > 0
             order by people_%d desc, opens_%d desc, a.entity_type = '', coalesce(t.name, a.entity_type)
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final EntityTypeRepository entityTypes;

    public ActivityService(NamedParameterJdbcTemplate jdbc, EntityTypeRepository entityTypes) {
        this.jdbc = jdbc; this.entityTypes = entityTypes;
    }

    public void count(ActivityRequest r) {
        boolean tab = r.action() == ActivityAction.OPEN_TAB;
        if (tab && (r.tab() == null || r.tab().isBlank())) throw new IllegalArgumentException("OPEN_TAB needs a tab");
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("action", r.action().name())
                .addValue("detail", tab ? r.tab() : "")
                // Only an open can be someone's first today; the API doesn't take a browser's word for more.
                .addValue("people", r.action() == ActivityAction.OPEN_DOCUMENT && r.firstToday() ? 1 : 0)
                .addValue("code", r.documentCode())
                .addValue("entityType", blankToNull(r.entityType()), Types.VARCHAR);
        if (jdbc.update(ADD, p) == 0) throw new NotFoundException("Document " + r.documentCode());
    }

    /** Totals for today and the days before it, `days` in all, for every visitor. */
    public ActivityReport report(int days) { return report(days, null); }

    /**
     * Totals for today and the days before it, `days` in all ({@link #ALL_TIME} for every day). {@code entityType}
     * narrows them to visitors of that type, {@link #NOT_PICKED} to those who haven't picked one; null for everyone.
     */
    public ActivityReport report(int days, String entityType) {
        Filter f = filter(days, entityType);
        var documents = jdbc.query(DOCUMENTS.formatted(f.sql()), f.params(), (rs, i) -> new DocumentClicks(rs.getString("document_code"),
                rs.getString("title"), rs.getString("type"), rs.getLong("people"), rs.getLong("opens"), rs.getLong("rbi_clicks")));
        var tabs = jdbc.query(TABS.formatted(f.sql()), f.params(), (rs, i) -> new TabClicks(rs.getString("tab"), rs.getLong("clicks")));
        return new ActivityReport(documents, tabs);
    }

    /** People, opens and clicks through to RBI per entity type, for each of {@link #PERIODS}, in one query. */
    public EntityTypeClicks byEntityType() {
        int allTime = PERIODS.indexOf(ALL_TIME);
        String columns = IntStream.range(0, PERIODS.size()).mapToObj(ActivityService::periodColumns).collect(Collectors.joining(",\n       "));
        List<EntityTypeRow> rows = jdbc.query(ENTITY_TYPES.formatted(columns, allTime, allTime), (rs, i) -> entityTypeRow(rs));
        return new EntityTypeClicks(PERIODS, rows);
    }

    private static EntityTypeRow entityTypeRow(ResultSet rs) throws SQLException {
        String code = rs.getString("entity_type");
        boolean picked = !code.isEmpty();
        String name = !picked ? NOT_PICKED_NAME : rs.getString("name") != null ? rs.getString("name") : code;
        return new EntityTypeRow(picked ? code : null, name, longs(rs, "people_%d"::formatted), longs(rs, "opens_%d"::formatted),
                longs(rs, "rbi_clicks_%d"::formatted));
    }

    private static List<Long> longs(ResultSet rs, IntFunction<String> column) throws SQLException {
        List<Long> out = new ArrayList<>();
        for (int i = 0; i < PERIODS.size(); i++) out.add(rs.getLong(column.apply(i)));
        return out;
    }

    /** The three totals of one period, named with the period's place in {@link #PERIODS}. */
    private static String periodColumns(int index) {
        int days = PERIODS.get(index);
        String within = days == ALL_TIME ? "" : " and a.day > " + TODAY + " - " + days;
        return "coalesce(sum(a.people) filter (where a.action = 'OPEN_DOCUMENT'%s), 0) as people_%d, ".formatted(within, index)
                + "coalesce(sum(a.clicks) filter (where a.action = 'OPEN_DOCUMENT'%s), 0) as opens_%d, ".formatted(within, index)
                + "coalesce(sum(a.clicks) filter (where a.action = 'OPEN_RBI'%s), 0) as rbi_clicks_%d".formatted(within, index);
    }

    /** The extra where conditions on activity_count {@code a} and their parameters. */
    private record Filter(String sql, MapSqlParameterSource params) {}

    private Filter filter(int days, String entityType) {
        if (days != ALL_TIME && (days < 1 || days > MAX_DAYS)) throw new IllegalArgumentException("days must be 1 to 365, or 0 for all time");
        StringBuilder sql = new StringBuilder();
        MapSqlParameterSource p = new MapSqlParameterSource();
        if (days != ALL_TIME) {
            sql.append(" and a.day > ").append(TODAY).append(" - :days");
            p.addValue("days", days);
        }
        String type = storedEntityType(entityType);
        if (type != null) {
            sql.append(" and a.entity_type = :entityType");
            p.addValue("entityType", type);
        }
        return new Filter(sql.toString(), p);
    }

    /** The stored value an entity type filter stands for: '' for {@link #NOT_PICKED}, null for no filter. */
    private String storedEntityType(String entityType) {
        String t = blankToNull(entityType);
        if (t == null) return null;
        if (t.equals(NOT_PICKED)) return "";
        return entityTypes.findByCode(t).orElseThrow(() -> EntityTypeRepository.unknownCode(t)).code;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
