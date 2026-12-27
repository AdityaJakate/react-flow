package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.DtoMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/** An editor marks an obligation as checked against RBI's text, or takes the mark back. */
@Service
public class ObligationReviewService {
    static final int MAX_PAGE = 200;

    private final ObligationRepository obligations;
    private final ObligationChangeLog changeLog;
    private final AuditLogRepository audit;
    private final ObjectMapper json;
    private final Clock clock;

    public ObligationReviewService(ObligationRepository obligations, ObligationChangeLog changeLog, AuditLogRepository audit,
                                   ObjectMapper json, Clock clock) {
        this.obligations = obligations; this.changeLog = changeLog; this.audit = audit; this.json = json; this.clock = clock;
    }

    /** One row of the review queue. */
    public record ReviewRow(String code, String documentCode, String documentTitle, String para, String title, String source,
                            String reviewState, String reviewedBy, Instant reviewedAt, boolean quoteVerified, String dueKind,
                            String dutyType, List<String> functions, String classifiedBy, boolean penalisedTheme) {
        public static ReviewRow of(Obligation o) {
            return new ReviewRow(o.code, o.document.code, DtoMapper.shortTitle(o.document), o.para, o.title, o.source,
                    o.reviewState.dbValue(), o.reviewedBy, o.reviewedAt, o.quoteVerified, DtoMapper.dbValue(o.dueKind),
                    DtoMapper.dbValue(o.dutyType), o.functions, DtoMapper.dbValue(o.classifiedBy),
                    o.penalisedTheme);
        }
    }

    public record ReviewPage(List<ReviewRow> items, int page, int size, long total) {}

    @Transactional
    public ReviewRow review(String code, boolean reviewed, String actor) {
        Obligation o = obligations.findByCode(code).orElseThrow(() -> new NotFoundException("Obligation " + code));
        o.markReviewed(reviewed, actor, clock.instant());
        changeLog.reviewed(o, actor, reviewed);
        audit.save(AuditLog.of(actor, reviewed ? "review" : "unreview", "obligation", code,
                json.createObjectNode().put("title", o.title).put("document", o.document.code)));
        return ReviewRow.of(o);
    }

    @Transactional(readOnly = true)
    public ReviewPage queue(ReviewState state, int page, int size) {
        int s = Math.max(1, Math.min(size, MAX_PAGE));
        Page<Obligation> p = obligations.findByReviewStateAndRetiredAtIsNull(state,
                PageRequest.of(Math.max(0, page), s, Sort.by("document.issuedOn").descending().and(Sort.by("sortOrder"))));
        return new ReviewPage(p.getContent().stream().map(ReviewRow::of).toList(), p.getNumber(), p.getSize(), p.getTotalElements());
    }
}
