package com.eqomply.rbisimplify.carveout;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.ai.AiSimplifyService;
import com.eqomply.rbisimplify.common.ConflictException;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.document.ParagraphVersionsChanged;
import com.eqomply.rbisimplify.entitytype.EntityClassAliasRepository;
import com.eqomply.rbisimplify.entitytype.EntityType;
import com.eqomply.rbisimplify.entitytype.EntityTypeRepository;
import com.eqomply.rbisimplify.obligation.*;
import com.eqomply.rbisimplify.obligation.ObligationText.FieldChange;
import com.eqomply.rbisimplify.review.ReviewRecorder;
import com.eqomply.rbisimplify.review.Verdict;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.*;

/**
 * Per-duty carve-outs (E7): finds RBI's narrowing sentences ({@link CarveOutRules}), proposes one for each duty they
 * govern (table obligation_carve_out), and changes who a duty covers only when an editor confirms it. Until then views
 * carry the notice "Who it covers may be narrower: see para X". When the sentence changes or goes, a confirmed
 * carve-out stops narrowing the duty (its rule goes back to the document's) and is proposed again.
 */
@Service
@Order(30)
public class CarveOuts implements AiSimplifyService.AfterReading {
    private static final Logger log = LoggerFactory.getLogger(CarveOuts.class);
    public static final String ACTOR = "carve-outs";
    static final String PROPOSED = "proposed", CONFIRMED = "confirmed", REJECTED = "rejected";
    /** The longest editor's note on a decision. */
    public static final int NOTE_MAX = 500;

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final TransactionTemplate fresh;
    private final DocumentRepository documents;
    private final ObligationRepository obligations;
    private final EntityTypeRepository entityTypes;
    private final EntityClassAliasRepository aliases;
    private final ReviewRecorder recorder;
    private final ObligationChangeLog changeLog;
    private final AuditLogRepository audit;
    private final ObjectMapper json;

    public CarveOuts(JdbcTemplate jdbc, PlatformTransactionManager txm, DocumentRepository documents, ObligationRepository obligations,
                     EntityTypeRepository entityTypes, EntityClassAliasRepository aliases, ReviewRecorder recorder,
                     ObligationChangeLog changeLog, AuditLogRepository audit, ObjectMapper json) {
        this.jdbc = jdbc; this.named = new NamedParameterJdbcTemplate(jdbc); this.documents = documents; this.obligations = obligations;
        this.entityTypes = entityTypes; this.aliases = aliases; this.recorder = recorder; this.changeLog = changeLog; this.audit = audit;
        this.json = json;
        this.fresh = new TransactionTemplate(txm);
        this.fresh.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** What scanning one document did: narrowing sentences found, duties they cover, proposals made, ones withdrawn. */
    public record Report(int sentences, int duties, int proposed, int withdrawn) {
        public static final Report NONE = new Report(0, 0, 0, 0);

        public Report plus(Report o) {
            return new Report(sentences + o.sentences, duties + o.duties, proposed + o.proposed, withdrawn + o.withdrawn);
        }
    }

    @Override
    public void afterReading(long documentId) {
        scan(documentId);
    }

    @EventListener
    public void onVersionsChanged(ParagraphVersionsChanged e) {
        try {
            scan(e.documentId());
        } catch (RuntimeException ex) {
            log.warn("Reading the carve-outs of {} after its text changed: {}", e.documentCode(), ex.toString());
        }
    }

    /** Scans the named documents, or every document with stored text. */
    public Report scanAll(List<String> codes) {
        List<Long> ids = codes == null || codes.isEmpty()
                ? jdbc.queryForList("select distinct document_id from paragraph order by 1", Long.class)
                : named.queryForList("select id from document where code in (:codes) order by id", new MapSqlParameterSource("codes", codes), Long.class);
        CarveOutRules.Vocabulary v = vocabulary();
        Report total = Report.NONE;
        for (Long id : ids) {
            try {
                total = total.plus(scan(id, v));
            } catch (RuntimeException e) {
                log.warn("Reading the carve-outs of document {}: {}", id, e.toString());
            }
        }
        return total;
    }

    public Report scan(long documentId) {
        return scan(documentId, vocabulary());
    }

    CarveOutRules.Vocabulary vocabulary() {
        Map<String, String> names = new LinkedHashMap<>();
        for (EntityType t : entityTypes.findAllByOrderBySortOrderAsc()) names.put(t.code, t.name);
        return CarveOutRules.of(names, aliases.load());
    }

    private record Row(String code, String sha, String state) {}

    private Report scan(long documentId, CarveOutRules.Vocabulary v) {
        Report r = fresh.execute(s -> scanNow(documentId, v));
        return r == null ? Report.NONE : r;
    }

    private Report scanNow(long documentId, CarveOutRules.Vocabulary v) {
        Document d = documents.findById(documentId).orElse(null);
        if (d == null) return Report.NONE;
        ParagraphIndex index = ParagraphIndex.of(d);
        List<CarveOutRules.Found> found = index.isEmpty() ? List.of() : CarveOutRules.find(index, v);
        Map<String, CarveOutRules.Found> byDuty = new LinkedHashMap<>();
        List<Obligation> live = obligations.findByDocumentOrderBySortOrder(d).stream().filter(o -> !o.retired()).toList();
        Map<String, List<ParagraphIndex.Para>> cited = new HashMap<>();
        if (!found.isEmpty()) for (Obligation o : live) cited.put(o.code, cited(o, index));
        for (CarveOutRules.Found f : found) {
            for (Obligation o : live) if (!byDuty.containsKey(o.code) && governs(f, o, cited.get(o.code))) byDuty.put(o.code, f);
        }
        Map<String, Row> rows = new HashMap<>();
        jdbc.query("select obligation_code, sentence_sha, state from obligation_carve_out where document_id = ?",
                rs -> { rows.put(rs.getString(1), new Row(rs.getString(1), rs.getString(2), rs.getString(3))); }, documentId);
        int proposed = 0, withdrawn = 0;
        for (var e : byDuty.entrySet()) {
            CarveOutRules.Found f = e.getValue();
            Row was = rows.remove(e.getKey());
            if (was != null && was.sha().equals(f.sentenceSha())) continue; // the editor's decision, or the proposal, stands
            if (was != null && CONFIRMED.equals(was.state())) unnarrow(e.getKey(), d, "RBI's carve-out sentence changed");
            jdbc.update("""
                    insert into obligation_carve_out (obligation_code, document_id, kind, address, sentence, sentence_sha, names, rule, state, found_at)
                    values (?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, 'proposed', now())
                    on conflict (obligation_code) do update set document_id = excluded.document_id, kind = excluded.kind,
                      address = excluded.address, sentence = excluded.sentence, sentence_sha = excluded.sentence_sha, names = excluded.names,
                      rule = excluded.rule, state = 'proposed', decided_by = null, decided_at = null, note = null, base_rule = null,
                      base_from = null, found_at = now()""",
                    e.getKey(), documentId, f.kind().value, cut(f.address(), 80), f.sentence(), f.sentenceSha(), write(names(f)), write(f.rule()));
            proposed++;
        }
        // Sentences that went: proposals are withdrawn; a confirmed one stops narrowing the duty.
        for (Row gone : rows.values()) {
            if (CONFIRMED.equals(gone.state())) unnarrow(gone.code(), d, "RBI's carve-out sentence is no longer in its text");
            jdbc.update("delete from obligation_carve_out where obligation_code = ?", gone.code());
            withdrawn++;
        }
        if (proposed + withdrawn > 0) log.info("Carve-outs of {}: {} sentences, {} duties, {} proposed, {} withdrawn", d.code, found.size(),
                byDuty.size(), proposed, withdrawn);
        return new Report(found.size(), byDuty.size(), proposed, withdrawn);
    }

    /** Whether the narrowing sentence governs this duty: by the paragraph it cites, and for a clause or sentence, where its quote sits. */
    static boolean governs(CarveOutRules.Found f, Obligation o, ParagraphIndex index) {
        return governs(f, o, cited(o, index));
    }

    /** The stored paragraphs a duty cites: its quote's paragraph and its citation's parts. */
    static List<ParagraphIndex.Para> cited(Obligation o, ParagraphIndex index) {
        List<ParagraphIndex.Para> cited = new ArrayList<>();
        for (String part : List.of(Objects.toString(o.quotePara, ""), Objects.toString(o.para, ""))) {
            if (part.isBlank()) continue;
            for (ParagraphIndex.Resolution r : index.resolveAll(part)) if (r.status() == ParagraphIndex.Status.FOUND) cited.addAll(r.paragraphs());
        }
        return cited;
    }

    static boolean governs(CarveOutRules.Found f, Obligation o, List<ParagraphIndex.Para> cited) {
        if (cited == null || cited.stream().noneMatch(f.targets()::contains)) return false;
        if (f.scope() == CarveOutRules.Scope.PARAGRAPH || f.scope() == CarveOutRules.Scope.CHAPTER) return true;
        // A clause or a sentence: only a duty whose quote is placed in that paragraph's text, inside it.
        if (!Obligation.ANCHOR_PARAGRAPH.equals(o.quoteAnchor) || o.quoteStart == null || o.quoteEnd == null || o.quoteSourceSha == null) return false;
        if (!o.quoteSourceSha.equals(QuoteSpan.sha(f.at().body()))) return false;
        int from, to;
        if (f.scope() == CarveOutRules.Scope.CLAUSE) {
            if (f.clause() == null) return true; // "this clause" outside any clause we read: the paragraph
            from = f.clause().start(); to = f.clause().end();
        } else { from = f.start(); to = f.end(); }
        return o.quoteStart < to && o.quoteEnd > from;
    }

    private static List<String> names(CarveOutRules.Found f) { return f.named().names(); }

    /** A confirmed carve-out no longer stands: the duty's rule goes back to its document's, logged in the register's changes. */
    private void unnarrow(String code, Document d, String why) {
        Obligation o = obligations.findByCode(code).orElse(null);
        if (o == null || o.applicabilityFrom != ApplicabilityFrom.CARVE_OUT) return;
        String before = text(o.applicability);
        restoreBase(o, d);
        changeLog.changed(o, d, ACTOR, Map.of("applicability", new FieldChange(before, text(o.applicability))));
        ObjectNode detail = json.createObjectNode().put("title", o.title).put("document", d.code).put("why", why);
        audit.save(AuditLog.of(ACTOR, "carve_out_withdrawn", "obligation", code, detail));
    }

    // ---- an editor's decision ----

    /** POST /api/admin/obligations/{code}/carve-out: {@code decision} "confirm" or "reject"; a reject needs a note. */
    public record Decision(String decision, String note) {}

    /**
     * Confirms the duty's carve-out (its rule becomes its present rule and the carve-out's, applicability_from
     * carve_out) or turns it down (the duty keeps who it covers; a confirmed one goes back to its document's rule). Both
     * add a review row and an admin-log row.
     *
     * @throws NotFoundException    for an unknown duty, or one with no carve-out
     * @throws ConflictException    when it was already decided that way
     */
    @Transactional
    public void decide(String code, Decision body, String actor) {
        String decision = body == null || body.decision() == null ? "" : body.decision().strip().toLowerCase(Locale.ROOT);
        if (!decision.equals("confirm") && !decision.equals("reject")) throw new IllegalArgumentException("decision must be confirm or reject.");
        String note = body.note() == null || body.note().isBlank() ? null : body.note().strip();
        if (note != null && note.length() > NOTE_MAX) throw new IllegalArgumentException("The note is at most " + NOTE_MAX + " characters.");
        if (decision.equals("reject") && note == null) throw new IllegalArgumentException("Say why the sentence doesn't narrow who the duty covers.");
        Obligation o = obligations.lockByCode(code).orElseThrow(() -> new NotFoundException("Obligation " + code));
        var rows = jdbc.queryForList("select state, rule::text rule, address, kind from obligation_carve_out where obligation_code = ?", code);
        if (rows.isEmpty()) throw new NotFoundException("No carve-out for obligation " + code);
        String state = (String) rows.get(0).get("state");
        String address = (String) rows.get(0).get("address");
        boolean confirm = decision.equals("confirm");
        if (confirm && CONFIRMED.equals(state)) throw new ConflictException("This carve-out is already confirmed.");
        if (!confirm && REJECTED.equals(state)) throw new ConflictException("This carve-out was already turned down.");
        String before = text(o.applicability);
        if (confirm) {
            JsonNode carve = read((String) rows.get(0).get("rule"));
            boolean editors = o.applicabilityFrom == ApplicabilityFrom.EDITOR;
            JsonNode base = editors ? o.applicability : o.document.applicability == null ? null : o.document.applicability;
            // The rule the duty had is kept with the carve-out, so turning it down later gives exactly that back.
            jdbc.update("update obligation_carve_out set base_rule = ?::jsonb, base_from = ? where obligation_code = ?",
                    base == null || base.isNull() ? null : base.toString(), editors ? "editor" : "inherited", code);
            o.applicability = combine(base, carve);
            o.applicabilityFrom = ApplicabilityFrom.CARVE_OUT;
        } else if (CONFIRMED.equals(state) && o.applicabilityFrom == ApplicabilityFrom.CARVE_OUT) {
            restoreBase(o, o.document);
        }
        jdbc.update("update obligation_carve_out set state = ?, decided_by = ?, decided_at = now(), note = ? where obligation_code = ?",
                confirm ? CONFIRMED : REJECTED, actor, note, code);
        String after = text(o.applicability);
        Map<String, FieldChange> changes = Objects.equals(before, after) ? Map.of() : Map.of("applicability", new FieldChange(before, after));
        recorder.record(o, ParagraphIndex.of(o.document), confirm ? Verdict.CARVE_OUT_CONFIRM : Verdict.CARVE_OUT_REJECT, null,
                note != null ? note : (confirm ? "Confirmed: " : "") + address + (confirm ? " narrows who it covers." : ""), actor, changes, List.of(), null);
        if (!changes.isEmpty()) changeLog.changed(o, o.document, actor, changes);
        ObjectNode detail = json.createObjectNode().put("title", o.title).put("document", o.document.code).put("address", address);
        if (note != null) detail.put("note", note);
        audit.save(AuditLog.of(actor, confirm ? "carve_out_confirm" : "carve_out_reject", "obligation", code, detail));
        obligations.flush();
    }

    /**
     * A confirmed carve-out no longer narrows the duty: it gets back the rule it had when the carve-out was confirmed, an
     * editor's rule as the editor's, else its document's rule as it stands now.
     */
    private void restoreBase(Obligation o, Document d) {
        var rows = jdbc.queryForList("select base_rule::text base_rule, base_from from obligation_carve_out where obligation_code = ?", o.code);
        boolean editors = !rows.isEmpty() && "editor".equals(rows.get(0).get("base_from"));
        if (editors) {
            String base = (String) rows.get(0).get("base_rule");
            o.applicability = base == null ? null : read(base);
            o.applicabilityFrom = ApplicabilityFrom.EDITOR;
        } else {
            o.applicability = d.applicability == null ? null : d.applicability.deepCopy();
            o.applicabilityFrom = ApplicabilityFrom.INHERITED;
        }
    }

    /** "all" of the duty's present rule and the carve-out's; the carve-out's alone when the present rule covers everyone. */
    static JsonNode combine(JsonNode base, JsonNode carve) {
        if (base == null || base.isNull() || base.isMissingNode()) return carve.deepCopy();
        ObjectNode all = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
        ArrayNode a = all.putArray("all");
        a.add(base.deepCopy());
        a.add(carve.deepCopy());
        return all;
    }

    private String write(Object o) {
        try {
            return json.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonNode read(String text) {
        try {
            return json.readTree(text);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String text(JsonNode rule) {
        return rule == null || rule.isNull() ? null : rule.toString();
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
