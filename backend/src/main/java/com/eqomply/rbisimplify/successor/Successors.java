package com.eqomply.rbisimplify.successor;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.DocumentStatusService;
import com.eqomply.rbisimplify.document.Dtos.SuccessorView;
import com.eqomply.rbisimplify.successor.SuccessorRules.Decision;
import com.eqomply.rbisimplify.successor.SuccessorRules.Duty;
import com.eqomply.rbisimplify.successor.SuccessorRules.Kind;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * Records where retired duties went (obligation_successor): by the rules ({@link SuccessorRules}) for duties of
 * withdrawn, superseded or repealed documents and of paragraphs an amendment deleted, and by an editor for the rest.
 * The rules work a row out again on every sweep until an editor answers; an editor's row is never changed by them.
 */
@Service
public class Successors {
    public static final String CAUSE_ENDED = "document_ended", CAUSE_DELETED = "paragraph_deleted";
    public static final String RULES = "rules", EDITOR = "editor";
    static final int CANDIDATES = 5;
    static final int MAX_NOTE = 1000;

    private final JdbcTemplate jdbc;
    private final DocumentStatusService statuses;
    private final AuditLogRepository auditLog;
    private final ObjectMapper json;
    private final Clock clock;

    public Successors(JdbcTemplate jdbc, DocumentStatusService statuses, AuditLogRepository auditLog, ObjectMapper json, Clock clock) {
        this.jdbc = jdbc; this.statuses = statuses; this.auditLog = auditLog; this.json = json; this.clock = clock;
    }

    /** A retired duty to decide for: deleted from {@code on}, its own document {@code documentId}. */
    public record Deleted(String code, long documentId, LocalDate on, Long causeDocumentId) {}

    /** What a sweep or a decision did. */
    public record Sweep(int decided, int unknown, int changed, int removed) {}

    // ---------- the rules ----------

    /** Duties retired because an amendment deleted their paragraph: decided among the same document's live duties now. */
    @Transactional
    public Sweep decideDeleted(List<Deleted> retired) {
        int decided = 0, unknown = 0, changed = 0;
        Map<Long, List<Deleted>> byDocument = new LinkedHashMap<>();
        for (Deleted d : retired) byDocument.computeIfAbsent(d.documentId(), k -> new ArrayList<>()).add(d);
        for (var e : byDocument.entrySet()) {
            Map<String, Deleted> info = new LinkedHashMap<>();
            e.getValue().forEach(d -> info.put(d.code(), d));
            List<Duty> gone = duties("o.code = any(?)", (Object) info.keySet().toArray(String[]::new));
            List<Duty> live = liveDuties(List.of(e.getKey()));
            for (Decision dec : SuccessorRules.decide(gone, live, Kind.DROPPED_BY_RBI)) {
                Deleted d = info.get(dec.retiredCode());
                if (write(dec, CAUSE_DELETED, d.causeDocumentId(), d.on())) changed++;
                decided++;
                if (dec.kind() == Kind.UNKNOWN) unknown++;
            }
        }
        return new Sweep(decided, unknown, changed, 0);
    }

    /**
     * Works out every rules row again: the duties of documents that have ended (withdrawn, superseded or repealed) among
     * the live duties of their successor documents, and duties of deleted paragraphs among their own document's. Rows of
     * documents that apply again are removed (an editor's are kept).
     */
    @Transactional
    public Sweep sweep() {
        LocalDate today = statuses.today();
        int decided = 0, unknown = 0, changed = 0;
        int removed = jdbc.update("""
                delete from obligation_successor s using obligation o, document d
                 where o.code = s.retired_code and d.id = o.document_id and s.cause = 'document_ended' and s.decided_by = 'rules'
                   and (d.end_kind is null or (d.ended_on is not null and d.ended_on > ?) or o.retired_at is not null)""", Date.valueOf(today));
        Map<String, String> editorRows = new HashMap<>();
        jdbc.query("select retired_code, decided_by from obligation_successor", rs -> { editorRows.put(rs.getString(1), rs.getString(2)); });
        record Ended(long id, LocalDate on, Long endedBy) {}
        List<Ended> ended = jdbc.query("""
                select d.id, d.ended_on, d.ended_by_id from document d
                 where d.end_kind is not null and (d.ended_on is null or d.ended_on <= ?)
                   and exists (select 1 from obligation o where o.document_id = d.id and o.retired_at is null)
                 order by d.id""", (rs, i) -> {
            long id = rs.getLong(1);
            Date on = rs.getDate(2);
            long by = rs.getLong(3);
            Long endedBy = rs.wasNull() ? null : by;
            return new Ended(id, on == null ? null : on.toLocalDate(), endedBy);
        }, Date.valueOf(today));
        Map<Long, List<Duty>> liveCache = new HashMap<>();
        DocumentStatusService.Statuses st = statuses.all();
        for (Ended d : ended) {
            List<Duty> gone = duties("o.document_id = ? and o.retired_at is null", d.id());
            gone.removeIf(x -> EDITOR.equals(editorRows.get(x.code())));
            if (gone.isEmpty()) continue;
            List<Long> docs = successorDocuments(d.id(), st);
            List<Duty> live = new ArrayList<>();
            for (Long doc : docs) live.addAll(liveCache.computeIfAbsent(doc, k -> liveDuties(List.of(k))));
            Long cause = d.endedBy() != null ? d.endedBy() : docs.isEmpty() ? null : docs.get(0);
            for (Decision dec : SuccessorRules.decide(gone, live, Kind.UNKNOWN)) {
                if (write(dec, CAUSE_ENDED, cause, d.on())) changed++;
                decided++;
                if (dec.kind() == Kind.UNKNOWN) unknown++;
            }
        }
        // Deleted paragraphs: a duty that was dropped, or not known, or whose successor went, is looked for again.
        record Row(String code, long documentId, LocalDate on, Long cause) {}
        List<Row> again = jdbc.query("""
                select s.retired_code, o.document_id, s.effective_on, s.cause_document_id
                  from obligation_successor s join obligation o on o.code = s.retired_code
                  left join obligation so on so.code = s.successor_code
                 where s.cause = 'paragraph_deleted' and s.decided_by = 'rules'
                   and (s.kind in ('dropped_by_rbi', 'unknown') or so.retired_at is not null or s.successor_code is null)""",
                (rs, i) -> {
                    String code = rs.getString(1);
                    long doc = rs.getLong(2);
                    Date on = rs.getDate(3);
                    long c = rs.getLong(4);
                    Long cause = rs.wasNull() ? null : c;
                    return new Row(code, doc, on == null ? null : on.toLocalDate(), cause);
                });
        if (!again.isEmpty()) {
            Sweep s = decideDeleted(again.stream().map(r -> new Deleted(r.code(), r.documentId(), r.on(), r.cause())).toList());
            changed += s.changed();
        }
        return new Sweep(decided, unknown, changed, removed);
    }

    /** Upserts a rules row; false when it already said the same (an editor's row is never touched). */
    private boolean write(Decision d, String cause, Long causeDocument, LocalDate on) {
        List<Map<String, Object>> now = jdbc.queryForList("select kind, successor_code, decided_by from obligation_successor where retired_code = ?",
                d.retiredCode());
        if (!now.isEmpty()) {
            Map<String, Object> r = now.get(0);
            if (EDITOR.equals(r.get("decided_by"))) return false;
            if (d.kind().value.equals(r.get("kind")) && Objects.equals(d.successorCode(), r.get("successor_code"))) return false;
            jdbc.update("""
                    update obligation_successor set kind = ?, successor_code = ?, cause = ?, cause_document_id = ?, effective_on = ?,
                           note = ?, score = ?, actor = 'rules', decided_at = ? where retired_code = ? and decided_by = 'rules'""",
                    d.kind().value, d.successorCode(), cause, causeDocument, on == null ? null : Date.valueOf(on), d.note(),
                    d.score() == null ? null : BigDecimal.valueOf(d.score()), Timestamp.from(clock.instant()), d.retiredCode());
            return true;
        }
        jdbc.update("""
                insert into obligation_successor (retired_code, kind, successor_code, cause, cause_document_id, effective_on, decided_by,
                                                  actor, note, score, decided_at)
                values (?, ?, ?, ?, ?, ?, 'rules', 'rules', ?, ?, ?)""",
                d.retiredCode(), d.kind().value, d.successorCode(), cause, causeDocument, on == null ? null : Date.valueOf(on), d.note(),
                d.score() == null ? null : BigDecimal.valueOf(d.score()), Timestamp.from(clock.instant()));
        return true;
    }

    /**
     * Where an ended document's duties may have gone: the document that ended it, the documents RBI's withdrawn list and
     * repeal annexes send its reference number to, and documents that say they repeal or replace it; live ones only.
     */
    List<Long> successorDocuments(long documentId, DocumentStatusService.Statuses st) {
        List<Long> ids = jdbc.queryForList("""
                select x from (
                  select d.ended_by_id as x, 0 as o from document d where d.id = ?
                  union all
                  select cw.to_document_id, 1 from circular_crosswalk cw join document d on d.id = ?
                   where cw.to_document_id is not null and coalesce(d.ref_no, '') <> '' and cw.ref_key <> ''
                     and cw.ref_key = regexp_replace(lower(d.ref_no), '[^a-z0-9]', '', 'g')
                  union all
                  select l.from_doc_id, 2 from document_link l where l.to_doc_id = ? and l.relation in ('Repeals', 'Replaced')
                  union all
                  select l.to_doc_id, 2 from document_link l where l.from_doc_id = ? and l.relation in ('Repealed by', 'Replaced by')
                ) s where x is not null and x <> ? order by o, x""", Long.class, documentId, documentId, documentId, documentId, documentId);
        LinkedHashSet<Long> out = new LinkedHashSet<>();
        for (Long id : ids) {
            var s = st.byId().get(id);
            if (s != null && s.live()) out.add(id);
        }
        return new ArrayList<>(out);
    }

    private List<Duty> liveDuties(List<Long> documentIds) {
        if (documentIds.isEmpty()) return List.of();
        return duties("o.document_id = any(?) and o.retired_at is null", (Object) documentIds.toArray(Long[]::new));
    }

    /** Duties by a where clause on obligation o: code, title and the shown RBI sentence. */
    private List<Duty> duties(String where, Object... args) {
        return jdbc.query(con -> {
            var ps = con.prepareStatement("select o.code, o.title, case when o.quote_verified then o.quote end from obligation o where "
                    + where + " order by o.sort_order, o.id");
            for (int i = 0; i < args.length; i++) {
                Object a = args[i];
                if (a instanceof String[] s) ps.setArray(i + 1, con.createArrayOf("varchar", s));
                else if (a instanceof Long[] l) ps.setArray(i + 1, con.createArrayOf("bigint", l));
                else ps.setObject(i + 1, a);
            }
            return ps;
        }, (rs, i) -> new Duty(rs.getString(1), rs.getString(2), rs.getString(3)));
    }

    // ---------- the admin page ----------

    public record Candidate(String code, String title, String documentCode, double score) {}

    public record Item(String code, String title, String documentCode, String documentTitle, String para, String quote, String cause,
                       String endKind, SuccessorView successor, Instant decidedAt, String actor, List<Candidate> candidates) {}

    public record Page(List<Item> items, int page, int size, long total, Map<String, Long> counts) {}

    static final List<String> STATES = List.of("unknown", "all", "rules", "editor", "carried_into", "changed_in", "dropped_by_rbi");

    /** GET /api/admin/successors. @throws IllegalArgumentException for an unknown state or a bad page (a 400) */
    @Transactional(readOnly = true)
    public Page list(String state, int page, int size) {
        String st = state == null || state.isBlank() ? "unknown" : state.strip();
        if (!STATES.contains(st)) throw new IllegalArgumentException("state must be one of " + String.join(", ", STATES) + ".");
        if (page < 0 || size < 1 || size > 200) throw new IllegalArgumentException("page from 0 and size from 1 to 200.");
        String where = switch (st) {
            case "all" -> "true";
            case "rules" -> "s.decided_by = 'rules'";
            case "editor" -> "s.decided_by = 'editor'";
            default -> "s.kind = '" + st + "'";
        };
        long[] total = {0};
        List<String> codes = jdbc.query("select s.retired_code, count(*) over () from obligation_successor s where " + where
                        + " order by s.decided_at desc, s.retired_code limit ? offset ?",
                (rs, i) -> { total[0] = rs.getLong(2); return rs.getString(1); }, size, page * size);
        DocumentStatusService.Statuses now = statuses.all();
        List<Item> items = codes.stream().map(c -> item(c, now)).flatMap(Optional::stream).toList();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String k : List.of("unknown", "carried_into", "changed_in", "dropped_by_rbi")) counts.put(k, 0L);
        jdbc.query("select kind, count(*) from obligation_successor group by kind", rs -> { counts.put(rs.getString(1), rs.getLong(2)); });
        counts.put("editor", Objects.requireNonNullElse(jdbc.queryForObject(
                "select count(*) from obligation_successor where decided_by = 'editor'", Long.class), 0L));
        return new Page(items, page, size, total[0], counts);
    }

    /** One row for the admin page, with the closest live duties to pick from. */
    @Transactional(readOnly = true)
    public Optional<Item> item(String code) {
        return item(code, statuses.all());
    }

    private Optional<Item> item(String code, DocumentStatusService.Statuses st) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                select s.retired_code, s.cause, s.decided_at, s.actor, o.title, o.para, case when o.quote_verified then o.quote end as quote,
                       o.document_id, d.code as doc_code, coalesce(d.short_title, d.title) as doc_title, d.end_kind
                  from obligation_successor s join obligation o on o.code = s.retired_code join document d on d.id = o.document_id
                 where s.retired_code = ?""", code);
        if (rows.isEmpty()) return Optional.empty();
        Map<String, Object> r = rows.get(0);
        long documentId = ((Number) r.get("document_id")).longValue();
        String cause = (String) r.get("cause");
        List<Long> docs = CAUSE_DELETED.equals(cause) ? List.of(documentId) : successorDocuments(documentId, st);
        Duty retired = new Duty(code, (String) r.get("title"), (String) r.get("quote"));
        List<Duty> live = liveDuties(docs);
        Map<String, String[]> about = new HashMap<>();
        if (!live.isEmpty()) jdbc.query(con -> {
            var ps = con.prepareStatement("select o.code, o.title, d.code from obligation o join document d on d.id = o.document_id where o.code = any(?)");
            ps.setArray(1, con.createArrayOf("varchar", live.stream().map(Duty::code).toArray(String[]::new)));
            return ps;
        }, rs -> { about.put(rs.getString(1), new String[]{rs.getString(2), rs.getString(3)}); });
        List<Candidate> candidates = SuccessorRules.candidates(retired, live, CANDIDATES).stream()
                .map(c -> new Candidate(c.code(), about.get(c.code())[0], about.get(c.code())[1], c.score())).toList();
        Timestamp at = (Timestamp) r.get("decided_at");
        return Optional.of(new Item(code, (String) r.get("title"), (String) r.get("doc_code"), (String) r.get("doc_title"),
                (String) r.get("para"), (String) r.get("quote"), cause, CAUSE_ENDED.equals(cause) ? (String) r.get("end_kind") : null,
                lines().of(code).orElse(null), at == null ? null : at.toInstant(), (String) r.get("actor"), candidates));
    }

    private SuccessorLines lines() { return new SuccessorLines(jdbc); }

    /** An editor's answer for one retired duty. */
    public record Answer(String kind, String successorCode, String note) {}

    /**
     * POST /api/admin/successors/{code}.
     *
     * @throws NotFoundException for a duty with no successor row
     * @throws IllegalArgumentException for a bad answer (a 400)
     */
    @Transactional
    public Item decide(String code, Answer a, String actor) {
        if (a == null || a.kind() == null) throw new IllegalArgumentException("Say where it went: kind carried_into, changed_in, dropped_by_rbi or unknown.");
        Kind kind = Kind.of(a.kind().strip());
        String successor = a.successorCode() == null || a.successorCode().isBlank() ? null : a.successorCode().strip();
        String note = a.note() == null || a.note().isBlank() ? null : a.note().strip();
        if (note != null && note.length() > MAX_NOTE) throw new IllegalArgumentException("Keep the note under 1000 characters.");
        Integer rows = jdbc.queryForObject("select count(*) from obligation_successor where retired_code = ?", Integer.class, code);
        if (rows == null || rows == 0) throw new NotFoundException("No retired duty " + code + " waits for where it went");
        if (kind.namesSuccessor()) {
            if (successor == null) throw new IllegalArgumentException("Name the duty it went to (successorCode).");
            if (successor.equals(code)) throw new IllegalArgumentException("A duty can't be its own successor.");
            List<Long> doc = jdbc.queryForList("select document_id from obligation where code = ? and retired_at is null", Long.class, successor);
            if (doc.isEmpty()) throw new IllegalArgumentException("Duty " + successor + " is not a live duty.");
            var s = statuses.all().byId().get(doc.get(0));
            if (s == null || !s.live()) throw new IllegalArgumentException("Duty " + successor + "'s document no longer applies.");
        } else if (successor != null) {
            throw new IllegalArgumentException(kind.value + " takes no successorCode.");
        }
        jdbc.update("""
                update obligation_successor set kind = ?, successor_code = ?, note = ?, decided_by = 'editor', actor = ?, score = null,
                       decided_at = ? where retired_code = ?""", kind.value, successor, note, actor, Timestamp.from(clock.instant()), code);
        var detail = json.createObjectNode().put("kind", kind.value);
        if (successor != null) detail.put("successor", successor);
        if (note != null) detail.put("note", note);
        auditLog.save(AuditLog.of(actor, "successor_" + kind.value, "obligation", code, detail));
        return item(code).orElseThrow();
    }
}
