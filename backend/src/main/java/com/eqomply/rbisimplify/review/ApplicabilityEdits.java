package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.applicability.ApplicabilityEngine;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.ObligationChangeLog;
import com.eqomply.rbisimplify.obligation.ObligationRepository;
import com.eqomply.rbisimplify.obligation.ObligationText.FieldChange;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Objects;

/**
 * An editor sets who one duty covers. The rule is checked first; once set it is the editor's (an AI re-run keeps
 * it), the change is audited and, when the rule differs, logged in the register's changes.
 */
@Service
public class ApplicabilityEdits {
    static final String ACTION = "applicability";

    private final ObligationRepository obligations;
    private final ApplicabilityEngine engine;
    private final ObligationChangeLog changeLog;
    private final AuditLogRepository audit;
    private final ObjectMapper json;

    public ApplicabilityEdits(ObligationRepository obligations, ApplicabilityEngine engine, ObligationChangeLog changeLog,
                              AuditLogRepository audit, ObjectMapper json) {
        this.obligations = obligations; this.engine = engine; this.changeLog = changeLog; this.audit = audit; this.json = json;
    }

    /**
     * @param rule the rule, or null for everyone its document covers
     * @throws IllegalArgumentException for a rule that is not well formed (a 400)
     */
    @Transactional
    public void set(String code, JsonNode rule, String actor) {
        JsonNode r = rule == null || rule.isNull() ? null : rule;
        engine.validate(r);
        Obligation o = obligations.findByCode(code).orElseThrow(() -> new NotFoundException("Obligation " + code));
        JsonNode before = o.applicability == null || o.applicability.isNull() ? null : o.applicability;
        o.setApplicabilityByEditor(r);
        // Compared as JSON, not text: the database keeps a rule's keys in its own order.
        if (!Objects.equals(before, r)) changeLog.changed(o, o.document, actor, Map.of(ACTION, new FieldChange(text(before), text(r))));
        ObjectNode detail = json.createObjectNode().put("title", o.title).put("document", o.document.code);
        detail.set("rule", r);
        audit.save(AuditLog.of(actor, ACTION, "obligation", code, detail));
    }

    private static String text(JsonNode rule) {
        return rule == null || rule.isNull() ? null : rule.toString();
    }
}
