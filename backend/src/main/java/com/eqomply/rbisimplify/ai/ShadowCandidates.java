package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.common.ConflictException;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.eqomply.rbisimplify.obligation.ClassificationBackfill;
import com.eqomply.rbisimplify.obligation.ClassifiedBy;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.ObligationMatcher;
import com.eqomply.rbisimplify.obligation.ObligationRepository;
import com.eqomply.rbisimplify.obligation.QuoteSpan;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.*;

/**
 * A shadow run's duties against the live register: what it would add, change and retire (paired by
 * {@link ObligationMatcher}, as a real reading is), and an editor's promote or discard. Promoting stores the shadow
 * reading exactly as a live run would ({@link AiSimplifyService#storeWithReport}, which keeps codes through
 * {@link AiObligationSync}), but only while RBI's text of the document is what the shadow run read. Both are
 * audit-logged.
 */
@Service
public class ShadowCandidates {
    private static final Logger log = LoggerFactory.getLogger(ShadowCandidates.class);

    private final DocumentRepository documents;
    private final ObligationRepository obligations;
    private final AiRunLog runs;
    private final AiSimplifyService simplify;
    private final AuditLogRepository audit;
    private final ClassificationBackfill classification;
    private final TransactionTemplate tx;
    private final ObjectMapper json = new ObjectMapper();

    public ShadowCandidates(DocumentRepository documents, ObligationRepository obligations, AiRunLog runs, AiSimplifyService simplify,
                            AuditLogRepository audit, ClassificationBackfill classification, TransactionTemplate tx) {
        this.documents = documents; this.obligations = obligations; this.runs = runs; this.simplify = simplify;
        this.audit = audit; this.classification = classification; this.tx = tx;
    }

    /** A duty as the shadow run wrote it or as the register holds it. {@code code}: the register's, when there is one. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Duty(String code, String title, String plain, String para, String address, String quote, String dueText,
                       String dutyType) {}

    /** One field that differs: the register's value and the shadow run's. */
    public record FieldChange(String old, @JsonProperty("new") String now) {}

    /** A live duty the shadow run would change, field by field (keys: title, plain, quote, para, address, due, dutyType). */
    public record Change(String code, Duty live, Duty candidate, Map<String, FieldChange> fields) {}

    /** GET .../candidates. Empty lists, and no run, when no shadow run is waiting. */
    public record Diff(Long aiRunId, Instant ranAt, String provider, String model, String promptVersion,
                       List<Duty> added, List<Change> changed, List<Duty> removed) {
        static Diff none() { return new Diff(null, null, null, null, null, List.of(), List.of(), List.of()); }
    }

    /** What a promote or discard did. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Result(Long aiRunId, Integer added, Integer changed, Integer removed, Integer discarded) {}

    public Diff diff(String code) {
        return tx.execute(s -> {
            Document d = document(code);
            return runs.pendingShadow(d.id).map(run -> diff(d, run)).orElseGet(Diff::none);
        });
    }

    /** Applies the waiting shadow run to the register. 409 when none is waiting or RBI's text changed since it ran. */
    public Result promote(String code, String user) {
        Result r = tx.execute(s -> {
            Document d = document(code);
            AiRunLog.PendingShadow run = runs.pendingShadow(d.id)
                    .orElseThrow(() -> new ConflictException("No shadow run of " + code + " is waiting."));
            String now = AiSimplifyService.prompt(d);
            if (now == null || !QuoteSpan.sha(now).equals(run.inputSha())) {
                throw new ConflictException("RBI's text of " + code + " has changed since the shadow run read it. Run it again.");
            }
            if (run.answer() == null) throw new ConflictException("The shadow run of " + code + " kept no answer to promote.");
            AiResult answer;
            try {
                answer = json.treeToValue(run.answer(), AiResult.class);
            } catch (JsonProcessingException e) {
                throw new ConflictException("The shadow run of " + code + " kept an answer that can't be read: " + e.getOriginalMessage());
            }
            Diff diff = diff(d, run);
            simplify.storeWithReport(d, new Simplifier.Answer(answer, Simplifier.Reply.DONE, run.model(), 0, 0));
            runs.close(run.id(), true, user);
            Result done = new Result(run.id(), diff.added().size(), diff.changed().size(), diff.removed().size(), null);
            audit.save(AuditLog.of(user, "PROMOTE_CANDIDATES", "document", code, detail(done, run)));
            return done;
        });
        try {
            classification.refreshPenalisedThemes();
        } catch (RuntimeException e) {
            log.warn("Penalised themes not refreshed after promoting {}: {}", code, e.toString());
        }
        return r;
    }

    /** Drops the waiting shadow run's duties. 409 when none is waiting. */
    public Result discard(String code, String user) {
        return tx.execute(s -> {
            Document d = document(code);
            AiRunLog.PendingShadow run = runs.pendingShadow(d.id)
                    .orElseThrow(() -> new ConflictException("No shadow run of " + code + " is waiting."));
            int n = runs.candidates(run.id()).size();
            runs.close(run.id(), false, user);
            Result done = new Result(run.id(), null, null, null, n);
            audit.save(AuditLog.of(user, "DISCARD_CANDIDATES", "document", code, detail(done, run)));
            return done;
        });
    }

    private ObjectNode detail(Result r, AiRunLog.PendingShadow run) {
        ObjectNode n = json.valueToTree(r);
        n.put("model", run.model());
        n.put("promptVersion", run.promptVersion());
        return n;
    }

    private Document document(String code) {
        return documents.findByCode(code).orElseThrow(() -> new NotFoundException("Document " + code));
    }

    private Diff diff(Document d, AiRunLog.PendingShadow run) {
        List<Obligation> live = obligations.findByDocumentOrderBySortOrder(d).stream()
                .filter(o -> Obligation.SOURCE_AI.equals(o.source) && !o.retired()).toList();
        List<AiRunLog.Candidate> candidates = runs.candidates(run.id());
        var matches = ObligationMatcher.match(live, o -> ObligationMatcher.Key.of(o.title, o.para),
                candidates, c -> ObligationMatcher.Key.of(c.title(), c.para()));
        List<Duty> added = new ArrayList<>();
        List<Change> changed = new ArrayList<>();
        List<Duty> removed = new ArrayList<>();
        for (var m : matches) {
            if (m.incoming() == null) { removed.add(of(m.existing())); continue; }
            if (m.existing() == null) { added.add(of(m.incoming(), null)); continue; }
            Map<String, FieldChange> fields = fields(m.existing(), m.incoming());
            if (!fields.isEmpty()) changed.add(new Change(m.existing().code, of(m.existing()), of(m.incoming(), m.existing().code), fields));
        }
        return new Diff(run.id(), run.ranAt(), run.provider(), run.model(), run.promptVersion(), added, changed, removed);
    }

    /** The fields a reader would see change. An editor's duty type stands through a new reading, so it isn't compared then. */
    static Map<String, FieldChange> fields(Obligation o, AiRunLog.Candidate c) {
        Map<String, FieldChange> f = new LinkedHashMap<>();
        put(f, "title", o.title, c.title());
        put(f, "plain", o.plain, c.plain());
        put(f, "quote", o.quote, c.quote());
        put(f, "para", o.para, c.para());
        put(f, "address", o.address, c.address());
        put(f, "due", o.dueText, c.dueText());
        if (o.classifiedBy != ClassifiedBy.EDITOR) put(f, "dutyType", o.dutyType == null ? null : o.dutyType.dbValue(), c.dutyType());
        return f;
    }

    private static void put(Map<String, FieldChange> f, String key, String old, String now) {
        String a = blankToNull(old), b = blankToNull(now);
        if (!Objects.equals(a == null ? null : a.strip(), b == null ? null : b.strip())) f.put(key, new FieldChange(a, b));
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s; }

    private static Duty of(Obligation o) {
        return new Duty(o.code, o.title, o.plain, o.para, o.address, o.quote, o.dueText, o.dutyType == null ? null : o.dutyType.dbValue());
    }

    private static Duty of(AiRunLog.Candidate c, String code) {
        return new Duty(code, c.title(), c.plain(), c.para(), c.address(), c.quote(), c.dueText(), c.dutyType());
    }

    /** What the admin's How it works page says about shadow runs. Keep it true when the rules above change. */
    @Component
    @Order(32)
    public static final class Description extends PartDescription {
        public Description() {
            super("shadow-run", "Trying a new AI reading before it reaches the register",
                    "Simplify with AI run with shadow=true, and the document page's shadow run card.",
                    List.of(
                            "A shadow run reads documents as a normal run does, but its duties go to a waiting list (obligation_candidate) and the register, the summary and the document don't change.",
                            "Without named documents, a shadow run reads documents the AI has already read whose last reading used an older prompt version, newest first.",
                            "The document page compares the waiting duties with the live ones, pairing them the way a new reading keeps codes: added, changed field by field, and removed.",
                            "Promote stores the shadow reading as a normal run would: matched duties keep their codes, new ones get new codes, unmatched ones are retired, and the summary and penalty notes are replaced. It is refused when RBI's text of the document has changed since the shadow run read it.",
                            "Discard drops the waiting duties. A newer shadow run of the same document replaces older waiting duties. Promote and Discard are written to the audit log."),
                    List.of(
                            "Only the newest shadow run of a document is kept waiting.",
                            "The comparison goes by titles and cited paragraphs, as code matching does, so a duty the AI reworded and moved shows as one removed and one added.",
                            "A shadow run spends AI credits like a normal run and counts toward the monthly budget."));
        }
    }
}
