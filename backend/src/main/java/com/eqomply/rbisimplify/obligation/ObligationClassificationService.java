package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.obligation.ObligationReviewService.ReviewRow;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/** An editor sets an obligation's duty type and functions. Their choice stands: AI re-runs and backfills keep it. */
@Service
public class ObligationClassificationService {
    static final String ACTION = "classify";

    private final ObligationRepository obligations;
    private final ObligationChangeLog changeLog;
    private final AuditLogRepository audit;
    private final ObjectMapper json;

    public ObligationClassificationService(ObligationRepository obligations, ObligationChangeLog changeLog, AuditLogRepository audit,
                                           ObjectMapper json) {
        this.obligations = obligations; this.changeLog = changeLog; this.audit = audit; this.json = json;
    }

    /**
     * @throws IllegalArgumentException for a missing or unknown duty type or an unknown function (a 400)
     * @throws NotFoundException for an unknown obligation code
     */
    @Transactional
    public ReviewRow classify(String code, String dutyType, List<String> functions, String actor) {
        DutyClassification next = DutyClassification.require(dutyType, functions);
        Obligation o = obligations.findByCode(code).orElseThrow(() -> new NotFoundException("Obligation " + code));
        Map<String, ObligationText.FieldChange> diff = DutyClassification.changes(o.classification(), next);
        o.classify(next, ClassifiedBy.EDITOR);
        changeLog.changed(o, o.document, actor, diff);
        ObjectNode detail = json.createObjectNode().put("title", o.title).put("document", o.document.code)
                .put("dutyType", next.type().dbValue());
        next.functionValues().forEach(detail.putArray("functions")::add);
        audit.save(AuditLog.of(actor, ACTION, "obligation", code, detail));
        return ReviewRow.of(o);
    }
}
