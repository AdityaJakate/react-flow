package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.document.DtoMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * The older review list of obligations in one review state. Marking a duty checked, or taking the mark back, is a
 * verdict ({@code review.ReviewVerdicts}), so it is kept in the duty's review record.
 */
@Service
public class ObligationReviewService {
    static final int MAX_PAGE = 200;

    private final ObligationRepository obligations;

    public ObligationReviewService(ObligationRepository obligations) {
        this.obligations = obligations;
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

    @Transactional(readOnly = true)
    public ReviewPage queue(ReviewState state, int page, int size) {
        int s = Math.max(1, Math.min(size, MAX_PAGE));
        Page<Obligation> p = obligations.findByReviewStateAndRetiredAtIsNull(state,
                PageRequest.of(Math.max(0, page), s, Sort.by("document.issuedOn").descending().and(Sort.by("sortOrder"))));
        return new ReviewPage(p.getContent().stream().map(ReviewRow::of).toList(), p.getNumber(), p.getSize(), p.getTotalElements());
    }
}
