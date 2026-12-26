package com.eqomply.rbisimplify.returns;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.obligation.DueRule;
import com.eqomply.rbisimplify.obligation.DueRuleParser;
import com.eqomply.rbisimplify.impact.ParaMentions;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.Map;

/**
 * An editor sets when a return is due, from the paragraph that says so: the wording is read with the same
 * {@link DueRuleParser} as duties and stored with who checked it and when. Every change is audited.
 */
@Service
public class ReturnDues {
    static final int MAX_TEXT = 300;
    static final int MAX_PARA = 60;
    static final String UNREADABLE = "We couldn't read when it is due from these words. Use RBI's wording, such as "
            + "'within 15 days from the end of each quarter'.";

    private final JdbcTemplate jdbc;
    private final DocumentRepository documents;
    private final AuditLogRepository audit;
    private final ObjectMapper json;
    private final Clock clock;

    public ReturnDues(JdbcTemplate jdbc, DocumentRepository documents, AuditLogRepository audit, ObjectMapper json, Clock clock) {
        this.jdbc = jdbc; this.documents = documents; this.audit = audit; this.json = json; this.clock = clock;
    }

    /** What the editor typed. */
    public record Request(String dueText, String documentCode, String para) {}

    /**
     * Reads and stores the rule. @throws IllegalArgumentException with a plain message for a request that can't be
     * stored (a 400); NotFoundException for an unknown return or document
     */
    @Transactional
    public void set(long returnId, Request req, String editor) {
        Map<String, Object> old = existing(returnId);
        String text = required(req.dueText(), "Due wording is required.");
        if (text.length() > MAX_TEXT) throw new IllegalArgumentException("Due wording must be " + MAX_TEXT + " characters or fewer.");
        String code = required(req.documentCode(), "Document is required.");
        String para = required(req.para(), "Paragraph is required.");
        if (para.length() > MAX_PARA) throw new IllegalArgumentException("Paragraph must be " + MAX_PARA + " characters or fewer.");
        Document doc = documents.findByCode(code).filter(d -> d.published)
                .orElseThrow(() -> new IllegalArgumentException("Document " + code + " is not in the library."));
        if (!hasParagraph(doc, para))
            throw new IllegalArgumentException("Paragraph " + para + " is not in " + code + "'s stored text.");
        DueRule rule = DueRuleParser.parse(text, null, null, para);
        if (rule.undatedKind()) throw new IllegalArgumentException(UNREADABLE);
        jdbc.update("""
                update rbi_return set due_kind = ?, due_frequency = ?, due_within_days = ?, due_event = ?, due_on = ?,
                       due_reference = ?, due_text = ?, due_para = ?, due_doc_id = ?, checked_by = ?, checked_at = ?
                 where id = ?""",
                rule.kind().dbValue(), rule.frequency() == null ? null : rule.frequency().dbValue(), rule.withinDays(),
                trim(rule.event(), MAX_TEXT), rule.dueOn() == null ? null : Date.valueOf(rule.dueOn()), rule.referenceDate(),
                text, para, doc.id, editor, Timestamp.from(clock.instant()), returnId);
        ObjectNode detail = json.createObjectNode();
        detail.set("old", json.valueToTree(old));
        detail.put("dueText", text).put("documentCode", code).put("para", para).put("kind", rule.kind().dbValue());
        audit.save(AuditLog.of(editor, "return_due", "rbi_return", String.valueOf(returnId), detail));
    }

    /** Removes the rule: the return shows "Check the paragraph" again. @throws NotFoundException for an unknown return */
    @Transactional
    public void clear(long returnId, String editor) {
        Map<String, Object> old = existing(returnId);
        jdbc.update("""
                update rbi_return set due_kind = null, due_frequency = null, due_within_days = null, due_event = null,
                       due_on = null, due_reference = null, due_text = null, due_para = null, due_doc_id = null,
                       checked_by = null, checked_at = null
                 where id = ?""", returnId);
        ObjectNode detail = json.createObjectNode();
        detail.set("old", json.valueToTree(old));
        audit.save(AuditLog.of(editor, "return_due_cleared", "rbi_return", String.valueOf(returnId), detail));
    }

    /** True when the document stores no paragraphs (nothing to check against) or one that the citation covers. */
    static boolean hasParagraph(Document doc, String para) {
        boolean any = false;
        for (var c : doc.chapters)
            for (var p : c.paragraphs) {
                any = true;
                if (ParaMentions.covers(para, p.no)) return true;
            }
        return !any;
    }

    /** The return's current due fields, for the audit row. */
    private Map<String, Object> existing(long returnId) {
        return jdbc.queryForList("select due_text, due_para, due_doc_id, checked_by from rbi_return where id = ?", returnId)
                .stream().findFirst().orElseThrow(() -> new NotFoundException("Return " + returnId));
    }

    private static String required(String value, String message) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(message);
        return value.strip().replaceAll("\\s+", " ");
    }

    private static String trim(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
