package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.document.Document;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

/** The only writer of the register's change log. Callers run inside their own transaction. */
@Service
public class ObligationChangeLog {
    private final ObligationChangeRepository changes;
    private final ObligationRepository obligations;
    private final ObjectMapper json;
    private final Clock clock;

    public ObligationChangeLog(ObligationChangeRepository changes, ObligationRepository obligations, ObjectMapper json, Clock clock) {
        this.changes = changes; this.obligations = obligations; this.json = json; this.clock = clock;
    }

    /** {@code cause} brought the obligation in, from the day the obligation or else the document takes effect. */
    public void added(Obligation o, Document cause, String actor) {
        write(o, cause, ObligationChange.Kind.ADDED, o.effectiveFrom != null ? o.effectiveFrom : cause.effectiveOn, actor, json.createObjectNode());
    }

    public void changed(Obligation o, Document cause, String actor, Map<String, ObligationText.FieldChange> fields) {
        if (fields.isEmpty()) return;
        ObjectNode detail = json.createObjectNode();
        ObjectNode f = detail.putObject("fields");
        fields.forEach((name, c) -> f.putObject(name).put("old", c.old()).put("new", c.now()));
        write(o, cause, ObligationChange.Kind.CHANGED, cause.effectiveOn, actor, detail);
    }

    public void retired(Obligation o, Document cause, String actor, LocalDate from) {
        write(o, cause, ObligationChange.Kind.RETIRED, from, actor, json.createObjectNode());
    }

    public void reviewed(Obligation o, String actor, boolean reviewed) {
        write(o, o.document, ObligationChange.Kind.REVIEWED, null, actor, json.createObjectNode().put("reviewed", reviewed));
    }

    /**
     * A document ended by another (a newer edition, a repeal) retires its obligations from the day it ended,
     * attributed to the document that ended it. Safe to call again: each obligation is retired once.
     *
     * @return how many obligations it retired now
     */
    public int retireForEndedDocument(Document ended, String actor) {
        if (ended.endedBy == null) return 0;
        Set<Long> done = changes.obligationIdsWith(ended.endedBy, ObligationChange.Kind.RETIRED);
        int n = 0;
        for (Obligation o : obligations.findByDocumentOrderBySortOrder(ended)) {
            if (done.contains(o.id)) continue;
            o.retiredBy = ended.endedBy;
            ObjectNode detail = json.createObjectNode();
            if (ended.endKind != null) detail.put("endKind", ended.endKind.dbValue());
            write(o, ended.endedBy, ObligationChange.Kind.RETIRED, ended.endedOn, actor, detail);
            n++;
        }
        return n;
    }

    private void write(Obligation o, Document cause, ObligationChange.Kind kind, LocalDate from, String actor, ObjectNode detail) {
        ObligationChange c = new ObligationChange();
        c.obligation = o; c.document = cause; c.kind = kind; c.effectiveFrom = from;
        c.changedAt = clock.instant(); c.actor = actor; c.detail = detail;
        changes.save(c);
    }
}
