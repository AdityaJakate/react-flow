package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.ComputedStatus;
import com.eqomply.rbisimplify.document.DocumentStatusService;
import com.eqomply.rbisimplify.entitytype.EntityType;
import com.eqomply.rbisimplify.entitytype.EntityTypeRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

/**
 * How much of each entity type's register an editor has checked, against the editor's target. A duty counts for a
 * type when it is in the register (live document, not retired, not a "takes effect" line) and its document's rule
 * names the type; it is checked when its review state is reviewed (editor-written duties are).
 */
@Service
public class ReviewCoverage {
    static final int MAX_NOTE = 300;

    private final JdbcTemplate jdbc;
    private final EntityTypeRepository entityTypes;
    private final ReviewTargetRepository targets;
    private final DocumentStatusService statuses;
    private final AuditLogRepository audit;
    private final ObjectMapper json;

    public ReviewCoverage(JdbcTemplate jdbc, EntityTypeRepository entityTypes, ReviewTargetRepository targets,
                          DocumentStatusService statuses, AuditLogRepository audit, ObjectMapper json) {
        this.jdbc = jdbc; this.entityTypes = entityTypes; this.targets = targets; this.statuses = statuses;
        this.audit = audit; this.json = json;
    }

    /** One entity type's coverage. {@code percent}: reviewed of live duties, one decimal. */
    public record CoverageRow(String entityType, String name, int liveDuties, int reviewed, double percent,
                              Integer targetPercent, LocalDate targetBy, String note) {}

    @Transactional(readOnly = true)
    public List<CoverageRow> all() {
        Map<String, int[]> counts = counts();
        Map<String, ReviewTarget> byType = new HashMap<>();
        targets.findAll().forEach(t -> byType.put(t.entityTypeCode, t));
        return entityTypes.findAllByOrderBySortOrderAsc().stream()
                .map(t -> row(t, counts.getOrDefault(t.code, new int[2]), byType.get(t.code))).toList();
    }

    @Transactional(readOnly = true)
    public CoverageRow of(String typeCode) {
        return all().stream().filter(r -> r.entityType().equals(typeCode)).findFirst()
                .orElseThrow(() -> new NotFoundException("Entity type " + typeCode));
    }

    /** Sets a type's target. @throws IllegalArgumentException for values out of range (a 400) */
    @Transactional
    public CoverageRow setTarget(String typeCode, Integer percent, LocalDate by, String note, String actor) {
        EntityType type = entityTypes.findByCode(typeCode).orElseThrow(() -> new NotFoundException("Entity type " + typeCode));
        if (percent == null || percent < 0 || percent > 100) throw new IllegalArgumentException("Target must be a whole percent from 0 to 100.");
        String n = note == null || note.isBlank() ? null : note.strip();
        if (n != null && n.length() > MAX_NOTE) throw new IllegalArgumentException("Keep the note under " + MAX_NOTE + " characters.");
        ReviewTarget t = targets.findById(type.code).orElseGet(ReviewTarget::new);
        t.entityTypeCode = type.code; t.targetPercent = percent; t.targetBy = by; t.note = n;
        targets.save(t);
        ObjectNode detail = json.createObjectNode().put("targetPercent", percent).put("targetBy", Objects.toString(by, null)).put("note", n);
        audit.save(AuditLog.of(actor, "review_target", "entity_type", type.code, detail));
        return of(type.code);
    }

    @Transactional
    public void clearTarget(String typeCode, String actor) {
        if (!targets.existsById(typeCode)) return;
        targets.deleteById(typeCode);
        audit.save(AuditLog.of(actor, "review_target_clear", "entity_type", typeCode, null));
    }

    static CoverageRow row(EntityType t, int[] count, ReviewTarget target) {
        return new CoverageRow(t.code, t.name, count[0], count[1], percent(count[1], count[0]),
                target == null ? null : target.targetPercent, target == null ? null : target.targetBy, target == null ? null : target.note);
    }

    static double percent(int part, int whole) {
        return whole == 0 ? 0 : Math.round(1000.0 * part / whole) / 10.0;
    }

    /** Live duties and reviewed duties per type code: one query over documents that name a type, live ones kept. */
    private Map<String, int[]> counts() {
        Map<Long, ComputedStatus> status = statuses.all().byId();
        Map<String, int[]> out = new HashMap<>();
        jdbc.query("""
                select t.code, d.id, count(*), count(*) filter (where o.review_state = 'reviewed')
                  from entity_type t
                  join document d on d.published and %s
                  join obligation o on o.document_id = d.id and %s
                 group by t.code, d.id""".formatted(DocumentEntityTypes.namesType("t.code"), DocumentEntityTypes.IN_ENTITY_REGISTER), rs -> {
            ComputedStatus s = status.get(rs.getLong(2));
            if (s == null || !s.live()) return;
            int[] n = out.computeIfAbsent(rs.getString(1), k -> new int[2]);
            n[0] += rs.getInt(3);
            n[1] += rs.getInt(4);
        });
        return out;
    }
}
