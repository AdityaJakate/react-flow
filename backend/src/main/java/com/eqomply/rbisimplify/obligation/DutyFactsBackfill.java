package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.common.DbValued;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Date;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Works out every stored duty's three dates ({@link InForceDates}) and, for AI duties whose bearer was never read, who
 * must do it ({@link BearerRules}). Writes only rows that change, one document at a time, and never touches a bearer an
 * editor set or locked, nor moves a duty an editor checked out of the register. Run by the job {@code backfill-duty-dates}; idempotent.
 */
@Service
public class DutyFactsBackfill {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final ObjectMapper json = new ObjectMapper();
    private final AtomicBoolean running = new AtomicBoolean();

    public DutyFactsBackfill(JdbcTemplate jdbc, TransactionTemplate tx, Clock clock) {
        this.jdbc = jdbc; this.tx = tx; this.clock = clock;
    }

    /**
     * {@code duties}: stored duties read; {@code datesChanged}: rows whose dates changed; {@code inForceAhead}: live
     * duties in force from a later day; {@code withFirstDue}: live duties with a first due date; {@code bearersRead}:
     * AI duties whose bearer the rules read now; {@code notEntity}: live duties that are not the entity's;
     * {@code bearersKeptChecked}: duties an editor checked that the rules read as another bearer's, kept in the register
     * for an editor to decide.
     */
    public record Report(Instant ranAt, int documents, int duties, int datesChanged, int inForceAhead, int withFirstDue,
                         int bearersRead, int bearersChanged, int notEntity, int bearersKeptChecked) {}

    /** Null when a run is already going. */
    public Report run() {
        if (!running.compareAndSet(false, true)) return null;
        try {
            LocalDate today = LocalDate.now(clock);
            List<Long> docs = jdbc.queryForList("select distinct document_id from obligation order by document_id", Long.class);
            int[] c = new int[8];
            for (Long id : docs) {
                int[] r = tx.execute(s -> one(id, today));
                if (r != null) for (int i = 0; i < c.length; i++) c[i] += r[i];
            }
            return new Report(clock.instant(), docs.size(), c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7]);
        } finally {
            running.set(false);
        }
    }

    private int[] one(long documentId, LocalDate today) {
        Map<String, Object> doc = jdbc.queryForMap("select issued_on, effective_on, preamble from document where id = ?", documentId);
        List<String> texts = new ArrayList<>();
        if (doc.get("preamble") != null) texts.add((String) doc.get("preamble"));
        Map<String, LocalDate> starts = new HashMap<>();
        jdbc.query("""
                select p.no, p.body, p.effective_from from paragraph p join chapter c on c.id = p.chapter_id
                 where p.document_id = ? order by c.sort_order, p.sort_order, p.id""", rs -> {
            if (rs.getString(2) != null) texts.add(rs.getString(2));
            Date from = rs.getDate(3);
            if (from != null) starts.putIfAbsent(ParagraphIndex.key(rs.getString(1)), from.toLocalDate());
        }, documentId);
        LocalDate issued = date(doc.get("issued_on")), effective = date(doc.get("effective_on"));
        InForceDates.DocumentDates dates = new InForceDates.DocumentDates(issued, effective, InForceDates.commencement(texts, issued), Map.copyOf(starts));
        int[] c = new int[8];
        jdbc.query("""
                select id, source, para, quote, quote_anchor, quote_start, quote_end, quote_source_sha, due_kind, due_frequency,
                       due_within_days, due_event, due_on, effective_from, reference_date, due_text, due_para, bearer, bearer_from,
                       locked_fields::text, issued_on, in_force_from, first_due_on, retired_at, review_state, second_check
                  from obligation where document_id = ?""", rs -> {
            Obligation o = new Obligation();
            o.source = rs.getString("source");
            o.para = rs.getString("para");
            o.quote = rs.getString("quote");
            o.quoteAnchor = rs.getString("quote_anchor");
            o.quoteStart = (Integer) rs.getObject("quote_start");
            o.quoteEnd = (Integer) rs.getObject("quote_end");
            o.quoteSourceSha = rs.getString("quote_source_sha");
            o.dueKind = DbValued.fromDb(DueKind.class, rs.getString("due_kind"));
            o.dueFrequency = DbValued.fromDb(DueFrequency.class, rs.getString("due_frequency"));
            o.dueWithinDays = (Integer) rs.getObject("due_within_days");
            o.dueEvent = rs.getString("due_event");
            o.dueOn = date(rs.getDate("due_on"));
            o.effectiveFrom = date(rs.getDate("effective_from"));
            o.referenceDate = rs.getString("reference_date");
            o.dueText = rs.getString("due_text");
            o.duePara = rs.getString("due_para");
            o.bearer = rs.getString("bearer");
            o.bearerFrom = rs.getString("bearer_from");
            o.lockedFields = locked(rs.getString(20));
            o.issuedOn = date(rs.getDate("issued_on"));
            o.inForceFrom = date(rs.getDate("in_force_from"));
            o.firstDueOn = date(rs.getDate("first_due_on"));
            boolean live = rs.getTimestamp("retired_at") == null;
            c[0]++;
            boolean datesChanged = InForceDates.apply(o, dates);
            boolean bearerChanged = false, bearerRead = false;
            // An editor checked it as the entity's duty: the rules don't move it out of the register (counted, left unread).
            boolean checked = ReviewState.REVIEWED.dbValue().equals(rs.getString("review_state")) || rs.getString("second_check") != null;
            if (Obligation.SOURCE_AI.equals(o.source) && o.bearerFrom == null && !o.locked(LockedFields.BEARER)) {
                String b = BearerRules.of(o.quoteSentence());
                if (checked && o.entityDuty() && !BearerRules.ENTITY.equals(b)) {
                    c[7]++;
                } else {
                    bearerChanged = !b.equals(o.bearer);
                    o.bearer = b;
                    o.bearerFrom = "rules";
                    bearerRead = true;
                    c[4]++;
                    if (bearerChanged) c[5]++;
                }
            }
            if (datesChanged) c[1]++;
            if (live && o.inForceFrom != null && o.inForceFrom.isAfter(today)) c[2]++;
            if (live && o.firstDueOn != null) c[3]++;
            if (live && !o.entityDuty()) c[6]++;
            if (datesChanged || bearerRead) {
                jdbc.update("""
                        update obligation set issued_on = ?, in_force_from = ?, first_due_on = ?, bearer = ?, bearer_from = ? where id = ?""",
                        sql(o.issuedOn), sql(o.inForceFrom), sql(o.firstDueOn), o.bearer, o.bearerFrom, rs.getLong("id"));
            }
        }, documentId);
        return c;
    }

    private List<String> locked(String text) {
        if (text == null || text.isBlank()) return new ArrayList<>();
        try {
            return json.readValue(text, new TypeReference<ArrayList<String>>() {});
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private static LocalDate date(Object v) {
        if (v == null) return null;
        if (v instanceof Date d) return d.toLocalDate();
        if (v instanceof LocalDate d) return d;
        return LocalDate.parse(v.toString());
    }

    private static Date sql(LocalDate d) {
        return d == null ? null : Date.valueOf(d);
    }
}
