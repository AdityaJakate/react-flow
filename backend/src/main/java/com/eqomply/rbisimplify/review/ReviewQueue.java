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
 * cites beside the AI's words, who it covers, and the error reports readers sent about it. Duties to check come in risk
 * order ({@link DutyRisk}), or one document at a time in the document's own order.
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

    /** Defined terms and carve-outs on review items (E5, E7); none when not set. */
    private volatile com.eqomply.rbisimplify.definition.TermViews termViews;
    private volatile com.eqomply.rbisimplify.carveout.CarveOutViews carveOutViews;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setStructureViews(com.eqomply.rbisimplify.definition.TermViews terms, com.eqomply.rbisimplify.carveout.CarveOutViews carveOuts) {
        this.termViews = terms; this.carveOutViews = carveOuts;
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
     * {@code sourceTag}: as on obligation views, {@code kind} AI_UNCHECKED, AUTO_CHECKED, REVIEWED, SECOND_CHECK_PENDING,
     * RBI_TEXT or OUR_MAPPING, with {@code reviewedBy}, {@code reviewedAt} and {@code address} for REVIEWED.
     * {@code textSha} / {@code aiLineSha}: fingerprints of RBI's text shown and of the duty's line, to send back with a
     * verdict. {@code lockedFields}: fields an editor changed. {@code secondCheck}: the verdict waiting for a second editor.
     * {@code highRisk}, {@code riskReasons}, {@code riskGroup}: why it comes where it does in the queue ({@link DutyRisk}).
     * {@code aiCheck}: the AI checker's latest answer. {@code retiredReason} / {@code replacedBy}: an editor's reject,
     * split or merge. {@code reopenedReason}: why a checked line came back. {@code bearer}: who must do it (a duty that
     * is not the entity's is out of the register). {@code issuedOn} / {@code inForceFrom} / {@code firstDueOn}: its three dates.
     * {@code clause}: the clause of the quoted paragraph the quote sits in, offsets as quoteStart (E1); {@code terms}: the
     * defined terms it uses (E5); {@code carveOut}: a sentence of RBI's that may narrow who it covers, for the editor to
     * confirm (E7).
     */
    public record ReviewItem(@JsonUnwrapped ReviewRow row, String plain, List<String> steps, String storedQuote, DueRuleView due,
                             String dueText, JsonNode applicability, String applicabilityFrom, JsonNode documentApplicability,
                             String documentSourceUrl, String documentStatusKind, List<ParagraphText> paragraphs, boolean textStored,
                             int reportsNew, int reportsTotal, String quoteSentence, Integer quoteStart, Integer quoteEnd,
                             String quotePara, String quoteAnchor, String address, Dtos.ChecksView checks,
                             Dtos.SourceTagView sourceTag, String textSha, String aiLineSha, List<String> lockedFields,
                             SecondCheckView secondCheck, boolean highRisk, List<DutyRisk.Reason> riskReasons, String riskGroup,
                             AiCheckView aiCheck, java.time.Instant retiredAt, String retiredReason, List<String> replacedBy,
                             String reopenedReason, String bearer, java.time.LocalDate issuedOn, java.time.LocalDate inForceFrom,
                             java.time.LocalDate firstDueOn, Dtos.ClauseView clause, List<Dtos.TermRef> terms, Dtos.CarveOutView carveOut) {
        /** The same item with who checked it left out, for the blind audit. */
        public ReviewItem blind() {
            ReviewRow r = new ReviewRow(row.code(), row.documentCode(), row.documentTitle(), row.para(), row.title(), row.source(),
                    row.reviewState(), null, null, row.quoteVerified(), row.dueKind(), row.dutyType(), row.functions(),
                    row.classifiedBy(), row.penalisedTheme());
            Dtos.SourceTagView tag = sourceTag == null ? null
                    : new Dtos.SourceTagView(sourceTag.kind(), null, null, sourceTag.address(), sourceTag.secondCheckReason());
            SecondCheckView sc = secondCheck == null ? null : new SecondCheckView(secondCheck.state(), secondCheck.reason(), null, secondCheck.at());
            return new ReviewItem(r, plain, steps, storedQuote, due, dueText, applicability, applicabilityFrom, documentApplicability,
                    documentSourceUrl, documentStatusKind, paragraphs, textStored, reportsNew, reportsTotal, quoteSentence, quoteStart,
                    quoteEnd, quotePara, quoteAnchor, address, checks, tag, textSha, aiLineSha, lockedFields, sc, highRisk, riskReasons,
                    riskGroup, aiCheck, retiredAt, retiredReason, replacedBy, reopenedReason, bearer, issuedOn, inForceFrom, firstDueOn,
                    clause, terms, carveOut);
        }
    }

    /** A verdict waiting for a second editor: what waits, who made it and when. */
    public record SecondCheckView(String state, String reason, String by, java.time.Instant at) {}

    /** The AI checker's latest answer on a duty. */
    public record AiCheckView(String verdict, String reason, String model, java.time.Instant at) {}

    /**
     * {@code progress}: only when working one document ({@code mode=document}). {@code total}: its live register duties;
     * {@code left}: still to check; {@code done}: checked, those waiting for a second check included.
     */
    public record ReviewQueuePage(List<ReviewItem> items, int page, int size, long total, Progress progress) {
        public ReviewQueuePage(List<ReviewItem> items, int page, int size, long total) { this(items, page, size, total, null); }
    }

    public record Progress(String document, int total, int left, int done, int pendingSecondCheck) {}

    /** Which duties a page of the queue holds. */
    public record Filter(String entityType, String document, boolean withReports) {}

    /** RISK: by {@link DutyRisk.Group}; REGISTER: newest document first, then the document's order; DOCUMENT: one document's duties in order. */
    public enum Order { RISK, REGISTER, DOCUMENT }

    /**
     * @param state  "unchecked" or "reviewed"
     * @param filter entityType: only duties of documents whose rule names this type; document: only this document's
     *               duties; withReports: only duties readers sent at least one report about. Nulls and false for all.
     *               total counts the duties that pass the filter.
     */
    public ReviewQueuePage page(String state, Filter filter, int page, int size) {
        return page(state, filter, Order.RISK, page, size);
    }

    /**
     * @param order RISK or REGISTER for the queue (reviewed duties are always latest review first); DOCUMENT needs
     *              {@code filter.document} and adds {@link Progress}
     */
    public ReviewQueuePage page(String state, Filter filter, Order order, int page, int size) {
        ReviewState s = DbValued.fromDb(ReviewState.class, state == null ? ReviewState.UNCHECKED.dbValue() : state);
        if (filter.entityType() != null && entityTypes.findByCode(filter.entityType()).isEmpty())
            throw EntityTypeRepository.unknownCode(filter.entityType());
        if (order == Order.DOCUMENT && (filter.document() == null || filter.document().isBlank()))
            throw new IllegalArgumentException("mode=document needs document=<code>.");
        int n = Math.max(1, Math.min(size, MAX_PAGE));
        int p = Math.max(0, page);
        List<Long> ids = liveIds(s, filter, order);
        List<Long> slice = ids.stream().skip((long) p * n).limit(n).toList();
        return new ReviewQueuePage(items(slice), p, n, ids.size(), order == Order.DOCUMENT ? progress(filter.document().strip()) : null);
    }

    /** How far one document's live register duties are checked. */
    Progress progress(String document) {
        Map<Long, ComputedStatus> status = statuses.all().byId();
        int[] c = new int[4];
        jdbc.query("""
                select o.review_state, o.second_check, d.id from obligation o join document d on d.id = o.document_id
                 where d.code = ? and %s""".formatted(DocumentEntityTypes.IN_ENTITY_REGISTER), rs -> {
            ComputedStatus st = status.get(rs.getLong(3));
            if (st == null || !st.live()) return;
            c[0]++;
            if (ReviewState.UNCHECKED.dbValue().equals(rs.getString(1))) c[1]++; else c[2]++;
            if (rs.getString(2) != null) c[3]++;
        }, document);
        return new Progress(document, c[0], c[1], c[2], c[3]);
    }

    /** One duty as the review screen shows it, whatever its state. */
    public ReviewItem item(String code) {
        Obligation o = obligations.findByCode(code).orElseThrow(() -> new NotFoundException("Obligation " + code));
        return items(List.of(o.id)).get(0);
    }

    /** Several duties as the review screen shows them, in the order of {@code codes}; unknown codes are left out. One read for all. */
    public List<ReviewItem> itemsFor(List<String> codes) {
        if (codes.isEmpty()) return List.of();
        Map<String, Long> ids = obligations.findByCodeIn(codes).stream().collect(Collectors.toMap(o -> o.code, o -> o.id));
        return items(codes.stream().map(ids::get).filter(Objects::nonNull).toList());
    }

    /**
     * Register duties in this state, on documents that are live today only. To check: in risk order ({@link DutyRisk}),
     * each group newest documents first, then in register order; or that order alone (REGISTER, DOCUMENT). Reviewed: the
     * latest review first.
     */
    private List<Long> liveIds(ReviewState state, Filter filter, Order order) {
        StringBuilder sql = new StringBuilder("""
                select o.id, o.document_id, o.due_kind, o.duty_type, o.penalised_theme, o.check_sentence_found, o.check_facts_match,
                       o.check_meaning_kept, o.check_due_read, o.ai_check, o.reopened_reason,
                       exists (select 1 from error_report r where r.obligation_code = o.code and r.status in ('received', 'being_checked')) open_report
                  from obligation o join document d on d.id = o.document_id
                 where d.published and %s and (? or o.review_state = ?)""".formatted(
                        // One document's list keeps the duties that aren't the entity's, so editors can see them and change the bearer.
                        order == Order.DOCUMENT ? DocumentEntityTypes.IN_REGISTER : DocumentEntityTypes.IN_ENTITY_REGISTER));
        // One document's list holds every live duty, checked or not: the completeness page counts them and merge picks from them.
        List<Object> args = new ArrayList<>(List.of(order == Order.DOCUMENT, state.dbValue()));
        String document = filter.document();
        if (document != null && !document.isBlank()) { sql.append(" and d.code = ?"); args.add(document.strip()); }
        if (filter.entityType() != null) { sql.append(" and ").append(DocumentEntityTypes.NAMES_TYPE); args.add(filter.entityType()); }
        if (filter.withReports()) sql.append(" and exists (select 1 from error_report r where r.obligation_code = o.code)");
        sql.append(order == Order.DOCUMENT ? " order by o.sort_order, o.id"
                : state == ReviewState.REVIEWED ? " order by o.reviewed_at desc nulls last, o.id desc"
                : " order by d.issued_on desc nulls last, d.id, o.sort_order, o.id");
        Map<Long, ComputedStatus> status = statuses.all().byId();
        List<long[]> out = new ArrayList<>();
        jdbc.query(sql.toString(), rs -> {
            ComputedStatus st = status.get(rs.getLong(2));
            if (st == null || !st.live()) return;
            Obligation o = new Obligation();
            o.dueKind = DbValued.fromDb(DueKind.class, rs.getString("due_kind"));
            o.dutyType = DbValued.fromDb(DutyType.class, rs.getString("duty_type"));
            o.penalisedTheme = rs.getBoolean("penalised_theme");
            o.checkSentenceFound = (Boolean) rs.getObject("check_sentence_found");
            o.checkFactsMatch = (Boolean) rs.getObject("check_facts_match");
            o.checkMeaningKept = (Boolean) rs.getObject("check_meaning_kept");
            o.checkDueRead = (Boolean) rs.getObject("check_due_read");
            o.aiCheck = rs.getString("ai_check");
            o.reopenedReason = rs.getString("reopened_reason");
            int group = state == ReviewState.UNCHECKED && order == Order.RISK ? DutyRisk.group(o, rs.getBoolean("open_report")).ordinal() : 0;
            out.add(new long[]{rs.getLong(1), group});
        }, args.toArray());
        // A stable sort keeps the SQL order inside each group.
        return out.stream().sorted(Comparator.comparingLong(x -> x[1])).map(x -> x[0]).toList();
    }

    private List<ReviewItem> items(List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        Map<Long, Obligation> byId = obligations.findAllById(ids).stream().collect(Collectors.toMap(o -> o.id, Function.identity()));
        Map<String, ErrorReports.Counts> counts = reports.counts(byId.values().stream().map(o -> o.code).toList());
        Map<Long, ParagraphIndex> texts = new HashMap<>();
        var today = statuses.today();
        var status = statuses.all();
        Map<String, AiCheckView> lastChecks = lastChecks(byId.values().stream().filter(o -> o.aiCheck != null).map(o -> o.code).toList());
        List<String> codes = byId.values().stream().map(o -> o.code).toList();
        Map<String, List<Dtos.TermRef>> terms = termViews == null ? Map.of() : termViews.ofDuties(codes);
        Map<String, Dtos.CarveOutView> carveOuts = carveOutViews == null ? Map.of() : carveOutViews.views(codes);
        List<ReviewItem> out = new ArrayList<>();
        for (Long id : ids) {
            Obligation o = byId.get(id);
            if (o == null) continue;
            Document d = o.document;
            ParagraphIndex index = texts.computeIfAbsent(d.id, k -> ParagraphIndex.of(d));
            ErrorReports.Counts c = counts.getOrDefault(o.code, ErrorReports.Counts.NONE);
            List<ParagraphText> shown = paragraphs(index, o.para, o.quotePara);
            AiCheckView check = o.aiCheck == null ? null : lastChecks.get(o.code);
            out.add(new ReviewItem(ReviewRow.of(o), o.plain, o.steps, o.quote, DtoMapper.due(o.dueRule()),
                    DueText.withReference(o.dueRule(), today), o.applicability, DtoMapper.dbValue(o.applicabilityFrom), d.applicability,
                    d.sourceUrl, status.of(d).kind().name(), shown, !index.isEmpty(), c.open(), c.total(),
                    o.quoteSentence(), o.quoteStart, o.quoteEnd, o.quotePara, o.quoteAnchor, o.address, DtoMapper.checks(o),
                    tagView(SourceTag.of(o)), ReviewFingerprints.textSha(shown.stream().map(ParagraphText::text).toList(), o.quote),
                    ReviewFingerprints.aiLineSha(o), List.copyOf(o.lockedFields),
                    o.secondCheckPending() ? new SecondCheckView(o.secondCheck, o.secondCheckReason, o.secondCheckFrom, o.secondCheckAt) : null,
                    DutyRisk.highRisk(o), DutyRisk.reasons(o, c.open() > 0), DutyRisk.group(o, c.open() > 0).value, check,
                    o.retiredAt, o.retiredReason, List.copyOf(o.replacedBy), o.reopenedReason,
                    o.bearer == null ? "entity" : o.bearer, o.issuedOn != null ? o.issuedOn : d.issuedOn, o.inForceFrom, o.firstDueOn,
                    o.clauseLabel == null ? null : new Dtos.ClauseView(o.clauseLabel, o.clauseStart, o.clauseEnd),
                    terms.getOrDefault(o.code, List.of()), carveOuts.get(o.code)));
        }
        return out;
    }

    /** The source tag as obligation views send it: kind, and for REVIEWED who, when and the clause address. */
    private static Dtos.SourceTagView tagView(SourceTag t) {
        return Dtos.SourceTagView.of(t);
    }

    /** Every answer of the AI checker on a duty, newest first. */
    public List<AiCheckView> aiChecks(String code) {
        return jdbc.query("select verdict, reason, model, at from obligation_check where obligation_code = ? order by at desc, id desc limit 50",
                (rs, i) -> new AiCheckView(rs.getString(1), rs.getString(2), rs.getString(3), rs.getTimestamp(4).toInstant()), code);
    }

    /** The AI checker's latest answer on each of these duties, in one query. */
    private Map<String, AiCheckView> lastChecks(List<String> codes) {
        if (codes.isEmpty()) return Map.of();
        Map<String, AiCheckView> out = new HashMap<>();
        jdbc.query("""
                select distinct on (obligation_code) obligation_code, verdict, reason, model, at from obligation_check
                 where obligation_code = any (?) order by obligation_code, at desc, id desc""",
                rs -> { out.put(rs.getString(1), new AiCheckView(rs.getString(2), rs.getString(3), rs.getString(4), rs.getTimestamp(5).toInstant())); },
                (Object) codes.toArray(new String[0]));
        return out;
    }

    /** The quoted paragraph first, then the others the citation names. */
    static List<ParagraphText> paragraphs(ParagraphIndex index, String citation, String quotePara) {
        LinkedHashSet<ParagraphIndex.Para> ps = new LinkedHashSet<>(quotePara == null ? List.of() : index.paragraphsFor(quotePara));
        ps.addAll(index.paragraphsFor(citation));
        return ps.stream().map(p -> new ParagraphText(p.no(), p.chapterName(), p.body(), index.label(p))).toList();
    }
}
