package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.common.DbValued;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.ComputedStatus;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentStatusService;
import com.eqomply.rbisimplify.document.DtoMapper;
import com.eqomply.rbisimplify.document.Dtos;
import com.eqomply.rbisimplify.document.Dtos.DueRuleView;
import com.eqomply.rbisimplify.entitytype.EntityTypeRepository;
import com.eqomply.rbisimplify.obligation.*;
import com.eqomply.rbisimplify.obligation.ObligationReviewService.ReviewRow;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The editor's review screen: register duties in one review state, each with RBI's stored text of the paragraphs it
 * cites beside the AI's words, who it covers, and the error reports readers sent about it.
 */
@Service
@Transactional(readOnly = true)
public class ReviewQueue {
    static final int MAX_PAGE = 100;

    private final JdbcTemplate jdbc;
    private final ObligationRepository obligations;
    private final EntityTypeRepository entityTypes;
    private final DocumentStatusService statuses;
    private final ErrorReports reports;

    public ReviewQueue(JdbcTemplate jdbc, ObligationRepository obligations, EntityTypeRepository entityTypes,
                       DocumentStatusService statuses, ErrorReports reports) {
        this.jdbc = jdbc; this.obligations = obligations; this.entityTypes = entityTypes; this.statuses = statuses; this.reports = reports;
    }

    /**
     * RBI's stored words of one cited paragraph ("Intro" for the preamble). {@code address}: its label as citations and
     * {@code quotePara} write it ("IV/2", "5.1", "Intro"), so the quoted span can be found in the right paragraph.
     */
    public record ParagraphText(String no, String chapter, String text, String address) {}

    /**
     * A {@link ReviewRow} with what an editor needs to check it. {@code storedQuote}: the AI's quote even when not
     * verified ({@code quoteVerified} says which). {@code paragraphs} is empty when the document's text is not stored.
     * {@code quoteSentence}: the exact quoted sentence. {@code quoteStart}/{@code quoteEnd}: where it sits, as character
     * offsets into the text of the paragraph whose {@code address} is {@code quotePara} when {@code quoteAnchor} is
     * "paragraph", or into {@code storedQuote} itself when it is "stored_quote" (RBI's paragraph text isn't stored).
     * {@code address}: the cited clause ("Ch IV, 2(1)(b)"). {@code checks}: the automatic checks (AI duties only).
     * {@code sourceTag}: as on obligation views, {@code kind} AI_UNCHECKED, AUTO_CHECKED, REVIEWED, RBI_TEXT or OUR_MAPPING,
     * with {@code reviewedBy}, {@code reviewedAt} and {@code address} for REVIEWED.
     */
    public record ReviewItem(@JsonUnwrapped ReviewRow row, String plain, List<String> steps, String storedQuote, DueRuleView due,
                             String dueText, JsonNode applicability, String applicabilityFrom, JsonNode documentApplicability,
                             String documentSourceUrl, String documentStatusKind, List<ParagraphText> paragraphs, boolean textStored,
                             int reportsNew, int reportsTotal, String quoteSentence, Integer quoteStart, Integer quoteEnd,
                             String quotePara, String quoteAnchor, String address, Dtos.ChecksView checks,
                             Dtos.SourceTagView sourceTag) {}

    public record ReviewQueuePage(List<ReviewItem> items, int page, int size, long total) {}

    /** Which duties a page of the queue holds. */
    public record Filter(String entityType, String document, boolean withReports) {}

    /**
     * @param state  "unchecked" or "reviewed"
     * @param filter entityType: only duties of documents whose rule names this type; document: only this document's
     *               duties; withReports: only duties readers sent at least one report about. Nulls and false for all.
     *               total counts the duties that pass the filter.
     */
    public ReviewQueuePage page(String state, Filter filter, int page, int size) {
        ReviewState s = DbValued.fromDb(ReviewState.class, state == null ? ReviewState.UNCHECKED.dbValue() : state);
        if (filter.entityType() != null && entityTypes.findByCode(filter.entityType()).isEmpty())
            throw EntityTypeRepository.unknownCode(filter.entityType());
        int n = Math.max(1, Math.min(size, MAX_PAGE));
        int p = Math.max(0, page);
        List<Long> ids = liveIds(s, filter);
        List<Long> slice = ids.stream().skip((long) p * n).limit(n).toList();
        return new ReviewQueuePage(items(slice), p, n, ids.size());
    }

    /** One duty as the review screen shows it, whatever its state. */
    public ReviewItem item(String code) {
        Obligation o = obligations.findByCode(code).orElseThrow(() -> new NotFoundException("Obligation " + code));
        return items(List.of(o.id)).get(0);
    }

    /**
     * Register duties in this state, on documents that are live today only. To check: newest documents first, then in
     * register order. Reviewed: the latest review first.
     */
    private List<Long> liveIds(ReviewState state, Filter filter) {
        StringBuilder sql = new StringBuilder("""
                select o.id, o.document_id from obligation o join document d on d.id = o.document_id
                 where d.published and %s and o.review_state = ?""".formatted(DocumentEntityTypes.IN_REGISTER));
        List<Object> args = new ArrayList<>(List.of(state.dbValue()));
        String document = filter.document();
        if (document != null && !document.isBlank()) { sql.append(" and d.code = ?"); args.add(document.strip()); }
        if (filter.entityType() != null) { sql.append(" and ").append(DocumentEntityTypes.NAMES_TYPE); args.add(filter.entityType()); }
        if (filter.withReports()) sql.append(" and exists (select 1 from error_report r where r.obligation_code = o.code)");
        sql.append(state == ReviewState.REVIEWED ? " order by o.reviewed_at desc nulls last, o.id desc"
                : " order by d.issued_on desc nulls last, d.id, o.sort_order, o.id");
        Map<Long, ComputedStatus> status = statuses.all().byId();
        List<Long> out = new ArrayList<>();
        jdbc.query(sql.toString(), rs -> {
            ComputedStatus st = status.get(rs.getLong(2));
            if (st != null && st.live()) out.add(rs.getLong(1));
        }, args.toArray());
        return out;
    }

    private List<ReviewItem> items(List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        Map<Long, Obligation> byId = obligations.findAllById(ids).stream().collect(Collectors.toMap(o -> o.id, Function.identity()));
        Map<String, ErrorReports.Counts> counts = reports.counts(byId.values().stream().map(o -> o.code).toList());
        Map<Long, ParagraphIndex> texts = new HashMap<>();
        var today = statuses.today();
        var status = statuses.all();
        List<ReviewItem> out = new ArrayList<>();
        for (Long id : ids) {
            Obligation o = byId.get(id);
            if (o == null) continue;
            Document d = o.document;
            ParagraphIndex index = texts.computeIfAbsent(d.id, k -> ParagraphIndex.of(d));
            ErrorReports.Counts c = counts.getOrDefault(o.code, ErrorReports.Counts.NONE);
            out.add(new ReviewItem(ReviewRow.of(o), o.plain, o.steps, o.quote, DtoMapper.due(o.dueRule()),
                    DueText.withReference(o.dueRule(), today), o.applicability, DtoMapper.dbValue(o.applicabilityFrom), d.applicability,
                    d.sourceUrl, status.of(d).kind().name(), paragraphs(index, o.para, o.quotePara), !index.isEmpty(), c.open(), c.total(),
                    o.quoteSentence(), o.quoteStart, o.quoteEnd, o.quotePara, o.quoteAnchor, o.address, DtoMapper.checks(o),
                    tagView(SourceTag.of(o))));
        }
        return out;
    }

    /** The source tag as obligation views send it: kind, and for REVIEWED who, when and the clause address. */
    private static Dtos.SourceTagView tagView(SourceTag t) {
        return new Dtos.SourceTagView(t.kind().name(), t.reviewedBy(), t.reviewedAt(), t.address());
    }

    /** The quoted paragraph first, then the others the citation names. */
    private static List<ParagraphText> paragraphs(ParagraphIndex index, String citation, String quotePara) {
        LinkedHashSet<ParagraphIndex.Para> ps = new LinkedHashSet<>(quotePara == null ? List.of() : index.paragraphsFor(quotePara));
        ps.addAll(index.paragraphsFor(citation));
        return ps.stream().map(p -> new ParagraphText(p.no(), p.chapterName(), p.body(), index.label(p))).toList();
    }
}
