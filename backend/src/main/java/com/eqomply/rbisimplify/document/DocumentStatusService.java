package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.document.DocumentStatusCalculator.ChangeLink;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Every document's status today, read in two queries and computed by {@link DocumentStatusCalculator}. */
@Service
public class DocumentStatusService {
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public DocumentStatusService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc; this.clock = clock;
    }

    public LocalDate today() { return LocalDate.now(clock); }

    /** Status by document id, today. */
    public Statuses all() {
        return all(today());
    }

    /** Status by document id as on {@code day}: the same rules, with that day in place of today. */
    public Statuses all(LocalDate day) {
        LocalDate today = day;
        Map<Long, DocumentFacts> facts = new HashMap<>();
        jdbc.query("""
                select d.id, d.doc_type, d.effective_on, d.end_kind, d.ended_on, (f.document_id is not null) as future_paras
                  from document d
                  left join (select distinct document_id from paragraph where effective_from > ?) f on f.document_id = d.id
                """, rs -> {
            facts.put(rs.getLong("id"), new DocumentFacts(rs.getString("doc_type"), date(rs.getDate("effective_on")),
                    EndKind.fromDb(rs.getString("end_kind")), date(rs.getDate("ended_on")), rs.getBoolean("future_paras"), null));
        }, Date.valueOf(today));
        List<ChangeLink> changes = jdbc.query("select from_doc_id, to_doc_id from document_link where relation = 'Changes'",
                (rs, i) -> new ChangeLink(rs.getLong(1), rs.getLong(2)));
        return new Statuses(DocumentStatusCalculator.computeAll(facts, changes, today), today);
    }

    /** The statuses of one day ({@code today} is that day). A document not in the map (just created) is computed from its own fields. */
    public record Statuses(Map<Long, ComputedStatus> byId, LocalDate today) {
        public ComputedStatus of(Document d) {
            ComputedStatus s = d.id == null ? null : byId.get(d.id);
            return s != null ? s : DocumentStatusCalculator.compute(
                    new DocumentFacts(d.docType, d.effectiveOn, d.endKind, d.endedOn, false, null), today);
        }

        public boolean live(Document d) { return of(d).live(); }
    }

    private static LocalDate date(Date d) { return d == null ? null : d.toLocalDate(); }
}
