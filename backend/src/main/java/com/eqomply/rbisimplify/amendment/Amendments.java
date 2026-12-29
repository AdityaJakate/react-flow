package com.eqomply.rbisimplify.amendment;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.common.ConflictException;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.*;
import com.eqomply.rbisimplify.impact.AmendmentReader;
import com.eqomply.rbisimplify.obligation.InForceDates;
import com.eqomply.rbisimplify.obligation.QuoteSpan;
import com.eqomply.rbisimplify.versions.CurrentText;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Applies amendments to their parent's text (E4): reads each amendment's instructions ({@link AmendmentGrammar}),
 * applies them to the parent as it stood on the day the amendment takes effect ({@link AmendmentApplier}), writes what
 * worked as new versions from that day, and records every operation in amendment_application: applied, failed with
 * the reason, pending, or applied by hand. Once the day has come, the parent's paragraphs and duties follow
 * ({@link CurrentText}).
 */
@Service
public class Amendments {
    private static final Logger log = LoggerFactory.getLogger(Amendments.class);
    public static final String APPLIED = "applied", FAILED = "failed", PENDING = "pending", MANUAL = "manual";
    static final List<String> STATUSES = List.of(APPLIED, FAILED, PENDING, MANUAL);
    private static final Pattern UNFIXED = Pattern.compile("\\b(as may be notified|on such date|to be notified|date to be notified)\\b",
            Pattern.CASE_INSENSITIVE);
    static final String NO_INSTRUCTION = "We found no instruction in this amendment that says how it changes the text, so nothing was "
            + "changed. If it does change the text, apply it by hand.";

    private final JdbcTemplate jdbc;
    private final DocumentRepository documents;
    private final AmendmentReader reader;
    private final ParagraphVersions versions;
    private final CurrentText current;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private final AuditLogRepository auditLog;
    private final Clock clock;

    public Amendments(JdbcTemplate jdbc, DocumentRepository documents, AmendmentReader reader, ParagraphVersions versions,
                      CurrentText current, TransactionTemplate tx, ObjectMapper json, AuditLogRepository auditLog, Clock clock) {
        this.jdbc = jdbc; this.documents = documents; this.reader = reader; this.versions = versions; this.current = current;
        this.tx = tx; this.json = json; this.auditLog = auditLog; this.clock = clock;
    }

    /** What applying one amendment (or many) did. */
    public record Report(int amendments, int applied, int failed, int pending, int alreadyInText, int versionsWritten, CurrentText.Report text) {
        static final Report NONE = new Report(0, 0, 0, 0, 0, 0, CurrentText.Report.NONE);

        Report plus(Report o) {
            return new Report(amendments + o.amendments, applied + o.applied, failed + o.failed, pending + o.pending,
                    alreadyInText + o.alreadyInText, versionsWritten + o.versionsWritten, text.plus(o.text));
        }
    }

    // ---------- applying ----------

    /** Every published amendment with stored text and a parent ({@code codes} null), or these ones; failed operations are left alone. */
    public Report applyAll(Collection<String> codes) {
        List<Long> ids = codes == null ? jdbc.queryForList("""
                select d.id from document d
                 where d.published and (d.doc_type = 'Amendment'
                        or exists (select 1 from document_link l where l.from_doc_id = d.id and l.relation = 'Changes')
                        or exists (select 1 from document_link l where l.to_doc_id = d.id and l.relation = 'Changed by'))
                   and (exists (select 1 from paragraph p where p.document_id = d.id) or coalesce(btrim(d.preamble), '') <> '')
                 order by d.issued_on nulls first, d.id""", Long.class)
                : codes.stream().map(c -> documents.findByCode(c).orElseThrow(() -> new NotFoundException("Document " + c)).id).toList();
        Report total = Report.NONE;
        for (Long id : ids) {
            try {
                total = total.plus(applyOne(id, false));
            } catch (RuntimeException e) {
                log.warn("Applying amendment {} failed: {}", id, e.toString());
            }
        }
        return total;
    }

    /** POST /api/admin/amendments/{code}/apply: every operation not applied or applied by hand, failed ones too. */
    public Applied retry(String code) {
        Document a = documents.findByCode(code).orElseThrow(() -> new NotFoundException("Document " + code));
        if (!isAmendment(a)) throw new IllegalArgumentException(code + " is not an amendment: it changes no document.");
        applyOne(a.id, true);
        return applied(code);
    }

    private boolean isAmendment(Document a) {
        return "Amendment".equals(a.docType) || !parents(a).isEmpty();
    }

    private List<Document> parents(Document a) {
        Map<Long, Document> byId = new LinkedHashMap<>();
        reader.targets(a).stream().filter(t -> "Changes".equals(t.relation())).map(AmendmentReader.Target::document)
                .forEach(d -> byId.putIfAbsent(d.id, d));
        return List.copyOf(byId.values());
    }

    /** A row already recorded for an operation. */
    private record Row(long id, String status, String opSha) {}

    private Report applyOne(long amendmentId, boolean retryFailed) {
        record Done(Report report, Long parentToSync) {}
        Done done = tx.execute(s -> {
            Document a = documents.findById(amendmentId).orElseThrow();
            List<Document> parents = parents(a);
            if (parents.isEmpty()) return new Done(Report.NONE, null);
            String text = textOf(a);
            List<AmendmentOperation> ops = new ArrayList<>(AmendmentGrammar.parse(text));
            List<Document> withText = parents.stream().filter(p -> versions.has(p.id) || versions.ensure(p.id) > 0).toList();
            boolean none = ops.isEmpty();
            // An amendment with no instruction we can read: said once, when it has text of its own and a parent's text is stored.
            if (none && (a.chapters.isEmpty() || withText.isEmpty())) return new Done(Report.NONE, null);
            if (none) ops.add(AmendmentOperation.unread(""));
            // Only one parent is ever guessed: with several, an instruction for one could match words in another's text.
            Document parent = parents.size() == 1 ? parents.get(0) : null;
            Map<Integer, Row> rows = rows(a.id, parent == null ? null : parent.id);
            LocalDate on = effectiveOn(a, text);
            int applied = 0, failed = 0, pending = 0, already = 0, written = 0;
            Map<Integer, AmendmentOperation> toTry = new LinkedHashMap<>();
            for (int i = 0; i < ops.size(); i++) {
                Row r = rows.get(i);
                String sha = sha(ops.get(i));
                // Applied (or applied by hand) is never applied again, even when the grammar now reads the instruction
                // differently: applying it twice could change the text twice.
                if (r != null && (APPLIED.equals(r.status()) || MANUAL.equals(r.status()))) continue;
                if (r != null && FAILED.equals(r.status()) && !retryFailed && r.opSha().equals(sha)) continue;
                toTry.put(i, ops.get(i));
            }
            if (toTry.isEmpty()) return new Done(Report.NONE, null);
            if (parent == null) {
                String codes = String.join(", ", parents.stream().map(p -> p.code).toList());
                boolean waits = withText.isEmpty();
                String why = waits ? "None of the " + parents.size() + " documents this amendment changes (" + codes + ") has its text stored yet, so this waits."
                        : "This amendment changes " + parents.size() + " documents (" + codes + "), and we can't tell which one each instruction is for.";
                for (var e : toTry.entrySet()) record(a, null, e.getKey(), e.getValue(), waits ? PENDING : FAILED, why, on, 0);
                return new Done(new Report(1, 0, waits ? 0 : toTry.size(), waits ? toTry.size() : 0, 0, 0, CurrentText.Report.NONE), null);
            }
            // Rows recorded while no parent could be chosen are replaced by this parent's.
            jdbc.update("delete from amendment_application where amendment_document_id = ? and parent_document_id is null and status = 'pending'", a.id);
            if (none) {
                record(a, parent, 0, ops.get(0), FAILED, NO_INSTRUCTION, on, 0);
                return new Done(new Report(1, 0, 1, 0, 0, 0, CurrentText.Report.NONE), null);
            }
            String waitWhy = !withText.contains(parent) ? "The text of " + parent.code + " isn't stored yet, so this waits until it is read."
                    : on == null ? "RBI hasn't fixed the day this takes effect yet, so this waits." : null;
            if (waitWhy != null) {
                for (var e : toTry.entrySet()) { record(a, parent, e.getKey(), e.getValue(), PENDING, waitWhy, on, 0); pending++; }
                return new Done(new Report(1, 0, 0, pending, 0, 0, CurrentText.Report.NONE), null);
            }
            List<StoredVersion> all = versions.of(parent.id);
            AmendmentApplier.Text snapshot = snapshot(parent, all, on);
            if (snapshot.paras().isEmpty()) {
                LocalDate from = VersionTimeline.firstDay(all.stream().map(StoredVersion::timeline).toList());
                String why = "It takes effect on " + com.eqomply.rbisimplify.obligation.DueText.date(on) + ", before the text we hold of "
                        + parent.code + (from == null ? "" : " (from " + com.eqomply.rbisimplify.obligation.DueText.date(from) + ")") + ".";
                for (var e : toTry.entrySet()) { record(a, parent, e.getKey(), e.getValue(), FAILED, why, on, 0); failed++; }
                return new Done(new Report(1, 0, failed, 0, 0, 0, CurrentText.Report.NONE), null);
            }
            AmendmentApplier.Outcome out = AmendmentApplier.apply(snapshot, toTry);
            Map<String, Integer> writtenBy = write(parent, all, on, "amendment:" + a.code, out);
            for (AmendmentApplier.Result r : out.results()) {
                AmendmentOperation op = toTry.get(r.index());
                switch (r.status()) {
                    case APPLIED -> {
                        int n = r.addresses().stream().mapToInt(x -> writtenBy.getOrDefault(x, 0)).sum();
                        record(a, parent, r.index(), op, APPLIED, null, on, n);
                        applied++; written += n;
                    }
                    case ALREADY_IN_TEXT -> { record(a, parent, r.index(), op, APPLIED, r.reason(), on, 0); already++; }
                    case FAILED -> { record(a, parent, r.index(), op, FAILED, r.reason(), on, 0); failed++; }
                }
            }
            boolean due = written > 0 && !on.isAfter(LocalDate.now(clock));
            return new Done(new Report(1, applied, failed, 0, already, written, CurrentText.Report.NONE), due ? parent.id : null);
        });
        if (done == null) return Report.NONE;
        if (done.parentToSync() == null) return done.report();
        CurrentText.Report text = current.sync(done.parentToSync());
        Report r = done.report();
        return new Report(r.amendments(), r.applied(), r.failed(), r.pending(), r.alreadyInText(), r.versionsWritten(), text);
    }

    /** The parent's paragraphs as they stood on {@code on}: the version of each that was valid that day, in reading order. */
    static AmendmentApplier.Text snapshot(Document parent, List<StoredVersion> all, LocalDate on) {
        List<AmendmentApplier.Para> paras = new ArrayList<>();
        boolean importedAfter = parent.textFetchedAt != null && !LocalDate.ofInstant(parent.textFetchedAt, java.time.ZoneId.of("Asia/Kolkata")).isBefore(on);
        List<StoredVersion> valid = new ArrayList<>();
        for (StoredVersion v : all) if (v.validOn(on)) valid.add(v);
        valid.sort(Comparator.comparingInt(StoredVersion::chapterSort).thenComparingInt(StoredVersion::sortOrder).thenComparing(StoredVersion::id));
        boolean allImport = !valid.isEmpty();
        for (StoredVersion v : valid) {
            paras.add(new AmendmentApplier.Para(v.address(), v.chapterCode(), v.chapterName(), v.chapterSort(), v.no(), v.heading(),
                    v.body() == null ? "" : v.body(), v.sortOrder()));
            if (!StoredVersion.IMPORT.equals(v.madeBy())) allImport = false;
        }
        String title = parent.shortTitle != null ? parent.shortTitle : parent.title;
        return new AmendmentApplier.Text(title, on, paras, importedAfter && allImport);
    }

    /** The outcome as versions from {@code on}; how many versions each address got. */
    private Map<String, Integer> write(Document parent, List<StoredVersion> all, LocalDate on, String madeBy, AmendmentApplier.Outcome out) {
        Map<String, List<StoredVersion>> byAddress = ParagraphVersions.byAddress(all);
        Map<String, Integer> n = new HashMap<>();
        for (var e : out.changed().entrySet()) {
            List<StoredVersion> vs = byAddress.getOrDefault(e.getKey(), List.of());
            StoredVersion at = vs.stream().filter(v -> v.validOn(on)).findFirst().orElse(null);
            if (at == null) continue;
            VersionTimeline.Plan plan = VersionTimeline.change(vs.stream().map(StoredVersion::timeline).toList(), on, e.getValue(), madeBy);
            n.merge(e.getKey(), versions.write(parent.id, plan, ParagraphVersions.Placing.of(at).from(parent.sourceUrl, Instant.now(clock))), Integer::sum);
        }
        // Sort places as stored, so each insert makes room after the right paragraph.
        Map<String, Integer> sort = new HashMap<>();
        for (StoredVersion v : all) sort.put(v.address(), v.sortOrder());
        for (AmendmentApplier.Inserted i : out.inserted()) {
            AmendmentApplier.Para p = i.para();
            int after = sort.getOrDefault(i.afterAddress(), p.sortOrder() - 1);
            versions.makeRoomAfter(parent.id, p.chapterCode(), after);
            sort.replaceAll((k, v) -> v > after ? v + 1 : v);
            List<StoredVersion> vs = byAddress.getOrDefault(p.address(), List.of());
            VersionTimeline.Plan plan = VersionTimeline.change(vs.stream().map(StoredVersion::timeline).toList(), on, p.body(), madeBy);
            int w = versions.write(parent.id, plan, new ParagraphVersions.Placing(p.address(), p.chapterCode(), p.chapterName(), p.chapterSort(),
                    p.no(), p.heading(), after + 1, null, parent.sourceUrl, Instant.now(clock)));
            sort.put(p.address(), after + 1);
            n.merge(p.address(), w, Integer::sum);
        }
        for (String address : out.deleted()) {
            List<StoredVersion> vs = byAddress.getOrDefault(address, List.of());
            VersionTimeline.Plan plan = VersionTimeline.change(vs.stream().map(StoredVersion::timeline).toList(), on, null, madeBy);
            if (plan.writes()) { versions.write(parent.id, plan, ParagraphVersions.Placing.of(vs.get(0))); n.merge(address, 1, Integer::sum); }
        }
        return n;
    }

    /** The amendment's own words, as the grammar reads them: its preamble, then each paragraph with its number. */
    static String textOf(Document a) {
        StringBuilder b = new StringBuilder();
        if (a.preamble != null && !a.preamble.isBlank()) b.append(a.preamble.strip()).append("\n");
        for (Chapter c : a.chapters)
            for (Paragraph p : c.paragraphs) {
                if (p.body == null || p.body.isBlank()) continue;
                String no = p.no == null ? "" : p.no.strip();
                boolean numbered = no.matches("\\d{1,3}[A-Za-z]{0,3}(?:\\.\\d{1,3})*");
                b.append(numbered ? no + ". " : "").append(p.body.strip()).append("\n");
            }
        return b.toString();
    }

    /**
     * The day the amendment takes effect: its commencement sentence (outside the quoted new text), else null when its
     * words say the day is yet to be notified, else its own effective date, else its issue date.
     */
    static LocalDate effectiveOn(Document a, String text) {
        String own = AmendmentGrammar.withoutQuotes(text);
        LocalDate c = InForceDates.commencement(List.of(own), a.issuedOn);
        if (c != null) return c;
        if (UNFIXED.matcher(own).find()) return null;
        return a.effectiveOn != null ? a.effectiveOn : a.issuedOn;
    }

    // ---------- the record ----------

    private Map<Integer, Row> rows(long amendmentId, Long parentId) {
        Map<Integer, Row> out = new HashMap<>();
        jdbc.query("select id, op_index, status, op_sha from amendment_application where amendment_document_id = ? and coalesce(parent_document_id, 0) = ?",
                rs -> { out.put(rs.getInt(2), new Row(rs.getLong(1), rs.getString(3), rs.getString(4))); },
                amendmentId, parentId == null ? 0L : parentId);
        return out;
    }

    private void record(Document a, Document parent, int index, AmendmentOperation op, String status, String reason, LocalDate on, int written) {
        Timestamp now = Timestamp.from(clock.instant());
        String opJson = operationJson(op).toString();
        jdbc.update("""
                insert into amendment_application (amendment_document_id, parent_document_id, op_index, operation, op_sha, status, reason,
                                                   effective_on, applied_at, versions_written, created_at, updated_at)
                values (?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?, ?, ?)
                on conflict (amendment_document_id, coalesce(parent_document_id, 0), op_index) do update
                   set operation = excluded.operation, op_sha = excluded.op_sha, status = excluded.status, reason = excluded.reason,
                       effective_on = excluded.effective_on, applied_at = excluded.applied_at,
                       versions_written = amendment_application.versions_written + excluded.versions_written,
                       decided_by = null, note = null, updated_at = excluded.updated_at""",
                a.id, parent == null ? null : parent.id, index, opJson, sha(op), status, cut(reason, 1000), on == null ? null : Date.valueOf(on),
                APPLIED.equals(status) ? now : null, written, now, now);
    }

    ObjectNode operationJson(AmendmentOperation op) {
        ObjectNode n = json.createObjectNode();
        n.put("kind", op.kind().value());
        n.put("target", op.target());
        n.put("part", op.part());
        n.put("oldWords", op.oldWords());
        n.put("newWords", op.newWords());
        if (op.before()) n.put("before", true);
        n.put("newNo", op.newNo());
        n.put("newText", op.newText());
        n.put("sentence", op.sentence());
        return n;
    }

    static String sha(AmendmentOperation op) {
        return QuoteSpan.sha(String.join("\u0000", String.valueOf(op.kind()), String.valueOf(op.target()), String.valueOf(op.part()),
                String.valueOf(op.oldWords()), String.valueOf(op.newWords()), String.valueOf(op.before()), String.valueOf(op.newNo()),
                String.valueOf(op.newText())));
    }

    // ---------- the admin page ----------

    public record Item(long id, String amendmentCode, String amendmentTitle, String parentCode, String parentTitle, int index, String kind,
                       String words, JsonNode operation, String sentence, String status, String reason, LocalDate effectiveOn,
                       Instant appliedAt, String decidedBy, String note, int versionsWritten, Instant updatedAt) {}

    public record ListPage(List<Item> items, Map<String, Long> counts) {}

    /** What one amendment's operations stand at, after an apply or a mark. */
    public record Applied(String amendmentCode, long applied, long failed, long pending, long manual, String message, List<Item> items) {}

    /** GET /api/admin/amendments. @throws IllegalArgumentException for an unknown status (a 400) */
    public ListPage list(String status, String amendmentCode) {
        String st = status == null || status.isBlank() ? "all" : status.strip();
        if (!st.equals("all") && !STATUSES.contains(st)) throw new IllegalArgumentException("status must be all, " + String.join(", ", STATUSES) + ".");
        Long amendmentId = null;
        if (amendmentCode != null && !amendmentCode.isBlank())
            amendmentId = documents.findByCode(amendmentCode.strip()).orElseThrow(() -> new NotFoundException("Document " + amendmentCode)).id;
        List<Item> items = items(st, amendmentId);
        Map<String, Long> counts = new LinkedHashMap<>();
        STATUSES.forEach(s -> counts.put(s, 0L));
        jdbc.query("select status, count(*) from amendment_application where (?::bigint is null or amendment_document_id = ?::bigint) group by status",
                rs -> { counts.put(rs.getString(1), rs.getLong(2)); }, amendmentId, amendmentId);
        return new ListPage(items, counts);
    }

    private List<Item> items(String status, Long amendmentId) {
        return jdbc.query("""
                select aa.id, ad.code, coalesce(ad.short_title, ad.title), pd.code, coalesce(pd.short_title, pd.title), aa.op_index,
                       aa.operation::text, aa.status, aa.reason, aa.effective_on, aa.applied_at, aa.decided_by, aa.note, aa.versions_written,
                       aa.updated_at
                  from amendment_application aa
                  join document ad on ad.id = aa.amendment_document_id
                  left join document pd on pd.id = aa.parent_document_id
                 where (? = 'all' or aa.status = ?) and (?::bigint is null or aa.amendment_document_id = ?::bigint)
                 order by ad.issued_on desc nulls last, ad.id desc, aa.op_index""", (rs, i) -> {
            JsonNode op = read(rs.getString(7));
            AmendmentOperation o = operationOf(op);
            Date on = rs.getDate(10);
            Timestamp at = rs.getTimestamp(11), upd = rs.getTimestamp(15);
            return new Item(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getInt(6),
                    o.kind().value(), o.sentence() != null && o.sentence().isEmpty() ? "No instruction found." : o.words(), op, o.sentence(),
                    rs.getString(8), rs.getString(9), on == null ? null : on.toLocalDate(), at == null ? null : at.toInstant(), rs.getString(12),
                    rs.getString(13), rs.getInt(14), upd == null ? null : upd.toInstant());
        }, status, status, amendmentId, amendmentId);
    }

    private JsonNode read(String s) {
        try {
            return json.readTree(s);
        } catch (Exception e) {
            return json.createObjectNode();
        }
    }

    static AmendmentOperation operationOf(JsonNode n) {
        AmendmentOperation.Kind kind;
        try {
            kind = AmendmentOperation.Kind.valueOf(n.path("kind").asText("unread").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            kind = AmendmentOperation.Kind.UNREAD;
        }
        return new AmendmentOperation(kind, text(n, "target"), text(n, "part"), text(n, "oldWords"), text(n, "newWords"),
                n.path("before").asBoolean(false), text(n, "newNo"), text(n, "newText"), text(n, "sentence"));
    }

    private static String text(JsonNode n, String f) {
        return n.hasNonNull(f) ? n.get(f).asText() : null;
    }

    /** The amendment's operations as they stand now, counted. */
    public Applied applied(String code) {
        Document a = documents.findByCode(code).orElseThrow(() -> new NotFoundException("Document " + code));
        List<Item> items = items("all", a.id);
        long ap = items.stream().filter(i -> APPLIED.equals(i.status())).count();
        long fa = items.stream().filter(i -> FAILED.equals(i.status())).count();
        long pe = items.stream().filter(i -> PENDING.equals(i.status())).count();
        long ma = items.stream().filter(i -> MANUAL.equals(i.status())).count();
        List<String> parts = new ArrayList<>();
        if (ap > 0) parts.add(ap + " applied");
        if (fa > 0) parts.add(fa + " failed");
        if (pe > 0) parts.add(pe + " waiting");
        if (ma > 0) parts.add(ma + " applied by hand");
        String message = parts.isEmpty() ? "Nothing to apply: no instruction to change the text was read." : String.join(", ", parts) + ".";
        return new Applied(code, ap, fa, pe, ma, Character.toUpperCase(message.charAt(0)) + message.substring(1), items);
    }

    /** The editor's request to mark operations applied by hand. */
    public record ManualRequest(String note, List<Long> ids) {}

    /**
     * POST /api/admin/amendments/{code}/mark-manual.
     *
     * @throws IllegalArgumentException without a note (a 400)
     * @throws ConflictException when a named operation is not failed or pending
     */
    public Applied markManual(String code, ManualRequest req, String actor) {
        Document a = documents.findByCode(code).orElseThrow(() -> new NotFoundException("Document " + code));
        String note = req == null || req.note() == null ? null : req.note().strip();
        if (note == null || note.isEmpty()) throw new IllegalArgumentException("Say what was done by hand (note).");
        if (note.length() > 1000) throw new IllegalArgumentException("Keep the note under 1000 characters.");
        List<Long> ids = req.ids() == null || req.ids().isEmpty() ? null : req.ids();
        tx.executeWithoutResult(s -> {
            List<Map<String, Object>> rows = jdbc.queryForList("select id, status from amendment_application where amendment_document_id = ?", a.id);
            Map<Long, String> byId = new HashMap<>();
            for (Map<String, Object> r : rows) byId.put(((Number) r.get("id")).longValue(), (String) r.get("status"));
            List<Long> marking = new ArrayList<>();
            if (ids == null) byId.forEach((id, st) -> { if (FAILED.equals(st) || PENDING.equals(st)) marking.add(id); });
            else for (Long id : ids) {
                String st = byId.get(id);
                if (st == null) throw new NotFoundException("Operation " + id + " of " + code);
                if (!FAILED.equals(st) && !PENDING.equals(st))
                    throw new ConflictException("Operation " + id + " is " + st + "; only failed or waiting operations can be marked as applied by hand.");
                marking.add(id);
            }
            if (marking.isEmpty()) throw new ConflictException("No failed or waiting operation of " + code + " to mark.");
            Timestamp now = Timestamp.from(clock.instant());
            for (Long id : marking)
                jdbc.update("update amendment_application set status = 'manual', decided_by = ?, note = ?, updated_at = ? where id = ?",
                        actor, note, now, id);
            ObjectNode detail = json.createObjectNode().put("note", note);
            marking.forEach(detail.putArray("ids")::add);
            auditLog.save(AuditLog.of(actor, "amendment_mark_manual", "document", code, detail));
        });
        return applied(code);
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
