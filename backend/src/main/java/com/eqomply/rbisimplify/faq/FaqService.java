package com.eqomply.rbisimplify.faq;

import com.eqomply.rbisimplify.faq.FaqDtos.DocumentFaqs;
import com.eqomply.rbisimplify.faq.FaqDtos.FaqDocumentLink;
import com.eqomply.rbisimplify.faq.FaqDtos.FaqLinkView;
import com.eqomply.rbisimplify.faq.FaqDtos.FaqPageRef;
import com.eqomply.rbisimplify.faq.FaqDtos.FaqPageSummary;
import com.eqomply.rbisimplify.faq.FaqDtos.FaqSearchItem;
import com.eqomply.rbisimplify.faq.FaqDtos.FaqSearchResult;
import com.eqomply.rbisimplify.faq.FaqDtos.LinkedFaq;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads RBI's FAQs for the reader (per paragraph of a document) and for search. */
@Service
public class FaqService {
    static final int DEFAULT_LIMIT = 20;
    static final int MAX_LIMIT = 100;
    private static final String RBI_CITES_FIRST = "case l.link_kind when 'rbi_cites' then 0 else 1 end";

    private final JdbcTemplate jdbc;

    public FaqService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** The questions tied to one document: per paragraph, and to the document as a whole; RBI's citations first. */
    public DocumentFaqs forDocument(long documentId) {
        Map<String, List<LinkedFaq>> byParagraph = new LinkedHashMap<>();
        List<LinkedFaq> whole = new ArrayList<>();
        jdbc.query("""
                select i.id, i.no, i.section, i.question, i.answer, f.external_id, f.title, f.source_url, f.issued_on, f.read_on,
                       l.para, l.link_kind, l.matched_on
                  from faq_link l join faq_item i on i.id = l.faq_item_id join rbi_faq f on f.id = i.faq_id
                 where l.document_id = ?
                 order by %s, f.title, i.sort_order""".formatted(RBI_CITES_FIRST),
                rs -> {
                    FaqLinkKind kind = FaqLinkKind.fromDb(rs.getString("link_kind"));
                    LinkedFaq faq = new LinkedFaq(rs.getLong("id"), rs.getString("no"), rs.getString("section"), rs.getString("question"),
                            rs.getString("answer"), page(rs), new FaqLinkView(kind.dbValue(), kind.label(), rs.getString("matched_on")));
                    String para = rs.getString("para");
                    if (para == null) whole.add(faq);
                    else byParagraph.computeIfAbsent(para, k -> new ArrayList<>()).add(faq);
                }, documentId);
        return byParagraph.isEmpty() && whole.isEmpty() ? DocumentFaqs.NONE : new DocumentFaqs(byParagraph, whole);
    }

    /**
     * Questions matching {@code q} (words, websearch syntax), within one FAQ page when {@code faq} (RBI's FAQ id) is
     * given; with only {@code faq}, that page's questions in RBI's order. Neither: no questions, just the pages.
     *
     * @throws IllegalArgumentException for a limit out of range (a 400)
     */
    public FaqSearchResult search(String q, String faq, int limit) {
        if (limit < 1 || limit > MAX_LIMIT) throw new IllegalArgumentException("limit must be from 1 to " + MAX_LIMIT + ".");
        String query = q == null ? "" : q.trim();
        String page = faq == null || faq.isBlank() ? null : faq.trim();
        List<FaqPageSummary> pages = pages();
        if (query.isEmpty() && page == null) return new FaqSearchResult(query, 0, limit, List.of(), pages);
        int[] total = {0};
        List<FaqSearchItem> items = jdbc.query("""
                with query as (select case when ? = '' then null else websearch_to_tsquery('english', ?) end as q)
                select i.id, i.no, i.section, i.question, i.answer, f.external_id, f.title, f.source_url, f.issued_on, f.read_on,
                       case when query.q is null then null
                            else ts_headline('english', i.answer, query.q, 'MaxWords=35,MinWords=12,StartSel=<b>,StopSel=</b>') end as snippet,
                       count(*) over () as total
                  from faq_item i join rbi_faq f on f.id = i.faq_id, query
                 where (query.q is null or i.search_vector @@ query.q) and (cast(? as varchar) is null or f.external_id = ?)
                 order by case when query.q is null then 0 else ts_rank(i.search_vector, query.q) end desc, f.title, i.sort_order
                 limit ?""",
                (rs, n) -> {
                    total[0] = rs.getInt("total");
                    return new FaqSearchItem(rs.getLong("id"), rs.getString("no"), rs.getString("section"), rs.getString("question"),
                            rs.getString("answer"), page(rs), rs.getString("snippet"), List.of());
                }, query, query, page, page, limit);
        Map<Long, List<FaqDocumentLink>> links = links(items.stream().map(FaqSearchItem::id).toList());
        List<FaqSearchItem> withLinks = items.stream().map(i -> new FaqSearchItem(i.id(), i.no(), i.section(), i.question(), i.answer(),
                i.faq(), i.snippet(), links.getOrDefault(i.id(), List.of()))).toList();
        return new FaqSearchResult(query, total[0], limit, withLinks, pages);
    }

    private Map<Long, List<FaqDocumentLink>> links(List<Long> itemIds) {
        Map<Long, List<FaqDocumentLink>> out = new LinkedHashMap<>();
        if (itemIds.isEmpty()) return out;
        jdbc.query("""
                select l.faq_item_id, d.code, coalesce(d.short_title, d.title), l.para, l.link_kind
                  from faq_link l join document d on d.id = l.document_id
                 where l.faq_item_id = any (?) and d.published
                 order by %s, d.code, l.para nulls first""".formatted(RBI_CITES_FIRST),
                ps -> ps.setArray(1, ps.getConnection().createArrayOf("bigint", itemIds.toArray())),
                rs -> {
                    FaqLinkKind kind = FaqLinkKind.fromDb(rs.getString(5));
                    out.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                            .add(new FaqDocumentLink(rs.getString(2), rs.getString(3), rs.getString(4), kind.dbValue(), kind.label()));
                });
        return out;
    }

    private List<FaqPageSummary> pages() {
        return jdbc.query("""
                select f.external_id, f.title, f.source_url, f.issued_on, f.read_on, count(i.id)
                  from rbi_faq f left join faq_item i on i.faq_id = f.id
                 group by f.id order by f.title""",
                (rs, n) -> new FaqPageSummary(rs.getString(1), rs.getString(2), rs.getString(3), date(rs, 4), date(rs, 5), rs.getInt(6)));
    }

    private static FaqPageRef page(ResultSet rs) throws SQLException {
        return new FaqPageRef(rs.getString("external_id"), rs.getString("title"), rs.getString("source_url"),
                date(rs, rs.findColumn("issued_on")), date(rs, rs.findColumn("read_on")));
    }

    private static LocalDate date(ResultSet rs, int column) throws SQLException {
        Date d = rs.getDate(column);
        return d == null ? null : d.toLocalDate();
    }
}
