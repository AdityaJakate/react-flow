package com.eqomply.rbisimplify.admin;

import com.eqomply.rbisimplify.common.NotFoundException;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * What hangs on a document, for the edit page and the question before Delete: its links to and from other documents,
 * what ended it and what it ended, and how many rows deleting it removes, leaves pointing nowhere, or keeps. The
 * counts follow the foreign keys in the migrations: "on delete cascade" rows are removed with it, "on delete set
 * null" rows stay unlinked, and rows that only hold its code (click totals, the edit log) stay as they are.
 */
@Service
@Transactional(readOnly = true)
public class DocumentDependencies {
    /** A document as a dependency names it. */
    public record DocumentRef(String code, String title) {}

    /** A document_link row seen from this document: out when this document links to the other one. */
    public record Link(String relation, String direction, String code, String title, String type) {}

    /** {@code label} is plain plural words, such as "duties". */
    public record Count(String key, String label, long count) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Dependencies(String code, String title, List<Link> links, DocumentRef endedBy, List<DocumentRef> ends,
                               List<Count> removedWithIt, List<Count> unlinked, List<Count> keptCounts) {}

    private enum Fate { REMOVED, UNLINKED, KEPT }

    /** One count: what it is called, what happens to its rows on delete, and the SQL for it (:id and :code bind). */
    private record Counted(String key, String label, Fate fate, String sql) {}

    private static final List<Counted> COUNTED = List.of(
            new Counted("versions", "versions", Fate.REMOVED, "select count(*) from document_version where document_id = :id"),
            new Counted("chapters", "chapters", Fate.REMOVED, "select count(*) from chapter where document_id = :id"),
            new Counted("paragraphs", "paragraphs", Fate.REMOVED, "select count(*) from paragraph where document_id = :id"),
            new Counted("duties", "duties", Fate.REMOVED, "select count(*) from obligation where document_id = :id"),
            new Counted("reports", "reader reports", Fate.REMOVED, """
                    select count(*) from error_report r join obligation o on o.code = r.obligation_code where o.document_id = :id"""),
            // Entries about its own duties, and entries it made on other documents' duties (retiring them).
            new Counted("changes", "register change entries", Fate.REMOVED, """
                    select count(*) from obligation_change c
                     where c.document_id = :id or c.obligation_id in (select o.id from obligation o where o.document_id = :id)"""),
            new Counted("returnLinks", "links from its duties to RBI returns", Fate.REMOVED, """
                    select count(*) from obligation_return x join obligation o on o.id = x.obligation_id where o.document_id = :id"""),
            new Counted("faqLinks", "FAQ links", Fate.REMOVED, "select count(*) from faq_link where document_id = :id"),
            new Counted("comparisons", "comparisons", Fate.REMOVED, "select count(*) from comparison where document_id = :id"),
            new Counted("comparisonRows", "comparison rows", Fate.REMOVED, """
                    select count(*) from comparison_row r join comparison c on c.id = r.comparison_id where c.document_id = :id"""),
            new Counted("aiRuns", "AI reading records", Fate.REMOVED, "select count(*) from ai_run where document_id = :id"),
            new Counted("shadowCandidates", "shadow run duties waiting", Fate.REMOVED,
                    "select count(*) from obligation_candidate where document_id = :id"),
            new Counted("reviewVerdicts", "editors' review verdicts on its duties", Fate.REMOVED, """
                    select count(*) from obligation_review r join obligation o on o.code = r.obligation_code where o.document_id = :id"""),
            new Counted("audits", "audits of its duties", Fate.REMOVED, """
                    select count(*) from obligation_audit a join obligation o on o.code = a.obligation_code where o.document_id = :id"""),
            new Counted("aiChecks", "AI checker answers on its duties", Fate.REMOVED, """
                    select count(*) from obligation_check c join obligation o on o.code = c.obligation_code where o.document_id = :id"""),
            new Counted("rejections", "remembered rejected duties", Fate.REMOVED,
                    "select count(*) from obligation_rejection where document_id = :id"),
            new Counted("dutySentences", "duty sentences found in its text", Fate.REMOVED,
                    "select count(*) from duty_sentence where document_id = :id"),
            new Counted("paragraphVersions", "paragraph versions", Fate.REMOVED, "select count(*) from paragraph_version where document_id = :id"),
            new Counted("amendmentOperations", "amendment operations it made or that change it", Fate.REMOVED, """
                    select count(*) from amendment_application where amendment_document_id = :id or parent_document_id = :id"""),
            new Counted("successorRows", "records of where its retired duties went", Fate.REMOVED, """
                    select count(*) from obligation_successor s join obligation o on o.code = s.retired_code where o.document_id = :id"""),
            new Counted("definedTerms", "terms its text defines", Fate.REMOVED, "select count(*) from defined_term where document_id = :id"),
            new Counted("dutyTermLinks", "links from its duties to defined terms", Fate.REMOVED, """
                    select count(*) from obligation_term t join obligation o on o.code = t.obligation_code where o.document_id = :id"""),
            new Counted("carveOuts", "carve-outs of its duties", Fate.REMOVED, """
                    select count(*) from obligation_carve_out c where c.document_id = :id
                        or c.obligation_code in (select code from obligation where document_id = :id)"""),
            new Counted("annexes", "annex PDFs read for it", Fate.REMOVED, "select count(*) from document_annex where document_id = :id"),
            new Counted("documentLinks", "links to and from other documents", Fate.REMOVED,
                    "select count(*) from document_link where from_doc_id = :id or to_doc_id = :id"),
            new Counted("penalties", "penalties", Fate.UNLINKED, "select count(*) from penalty where document_id = :id"),
            new Counted("inboxItems", "inbox items", Fate.UNLINKED, "select count(*) from inbox_item where document_id = :id"),
            new Counted("endedDocuments", "documents it ended", Fate.UNLINKED, "select count(*) from document where ended_by_id = :id"),
            new Counted("retiredDuties", "duties of other documents it retired", Fate.UNLINKED,
                    "select count(*) from obligation where retired_by_doc_id = :id and document_id <> :id"),
            new Counted("crosswalkRows", "old circulars pointing to it", Fate.UNLINKED,
                    "select count(*) from circular_crosswalk where to_document_id = :id"),
            new Counted("returnDueRules", "return due rules citing it", Fate.UNLINKED, "select count(*) from rbi_return where due_doc_id = :id"),
            new Counted("successorsHere", "retired duties of other documents that went to its duties", Fate.UNLINKED, """
                    select count(*) from obligation_successor s join obligation o on o.code = s.successor_code
                     where o.document_id = :id and s.retired_code not in (select code from obligation where document_id = :id)"""),
            new Counted("successorCauses", "records of retired duties naming it as the cause", Fate.UNLINKED,
                    "select count(*) from obligation_successor where cause_document_id = :id"),
            new Counted("clicks", "clicks counted", Fate.KEPT, "select coalesce(sum(clicks), 0) from activity_count where document_code = :code"),
            new Counted("auditEntries", "edit log entries", Fate.KEPT,
                    "select count(*) from audit_log where entity = 'document' and entity_id = :code"));

    /** Every count as one column of one row, so all of them take a single round trip. */
    private static final String COUNTS = COUNTED.stream().map(c -> "(" + c.sql() + ") as \"" + c.key() + "\"")
            .collect(Collectors.joining(",\n       ", "select ", ""));

    private static final String DOCUMENT = """
            select d.id, d.code, coalesce(d.short_title, d.title) as title, e.code as ended_by_code,
                   coalesce(e.short_title, e.title) as ended_by_title
              from document d left join document e on e.id = d.ended_by_id
             where d.code = :code""";

    private static final String LINKS = """
            select l.relation, 'out' as direction, d.code, coalesce(d.short_title, d.title) as title, d.doc_type, l.sort_order
              from document_link l join document d on d.id = l.to_doc_id where l.from_doc_id = :id
            union all
            select l.relation, 'in', d.code, coalesce(d.short_title, d.title), d.doc_type, l.sort_order
              from document_link l join document d on d.id = l.from_doc_id where l.to_doc_id = :id
             order by direction desc, sort_order, code""";

    private static final String ENDS = """
            select code, coalesce(short_title, title) as title from document where ended_by_id = :id order by issued_on, code""";

    private final NamedParameterJdbcTemplate jdbc;

    public DocumentDependencies(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Dependencies of(String code) {
        Found d = find(code);
        MapSqlParameterSource p = new MapSqlParameterSource("id", d.id()).addValue("code", d.code());
        List<Link> links = jdbc.query(LINKS, p, (rs, i) -> new Link(rs.getString("relation"), rs.getString("direction"),
                rs.getString("code"), rs.getString("title"), rs.getString("doc_type")));
        List<DocumentRef> ends = jdbc.query(ENDS, p, (rs, i) -> new DocumentRef(rs.getString("code"), rs.getString("title")));
        Map<String, Object> counts = jdbc.queryForMap(COUNTS, p);
        return new Dependencies(d.code(), d.title(), links, d.endedBy(), ends,
                nonZero(counts, Fate.REMOVED), nonZero(counts, Fate.UNLINKED), nonZero(counts, Fate.KEPT));
    }

    private record Found(long id, String code, String title, DocumentRef endedBy) {}

    private Found find(String code) {
        List<Found> found = jdbc.query(DOCUMENT, new MapSqlParameterSource("code", code), (rs, i) -> new Found(rs.getLong("id"),
                rs.getString("code"), rs.getString("title"),
                rs.getString("ended_by_code") == null ? null : new DocumentRef(rs.getString("ended_by_code"), rs.getString("ended_by_title"))));
        if (found.isEmpty()) throw new NotFoundException("Document " + code);
        return found.get(0);
    }

    /** The counts of one fate that are above zero, in {@link #COUNTED} order. */
    private static List<Count> nonZero(Map<String, Object> counts, Fate fate) {
        List<Count> out = new ArrayList<>();
        for (Counted c : COUNTED) {
            if (c.fate() != fate) continue;
            long n = ((Number) counts.get(c.key())).longValue();
            if (n > 0) out.add(new Count(c.key(), c.label(), n));
        }
        return out;
    }
}
