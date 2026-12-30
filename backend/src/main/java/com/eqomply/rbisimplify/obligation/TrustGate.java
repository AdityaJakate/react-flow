package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.ai.AiSimplifyService;
import com.eqomply.rbisimplify.document.Dtos.ObligationView;
import com.eqomply.rbisimplify.document.ViewService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Whether the register can be trusted, as numbers: obligations of documents that no longer apply (must be 0),
 * quotes shown that are not RBI's words (must be 0), stored quotes the cited text does not contain (must be none),
 * the share of live obligations with no date (target under 5%), AI duties whose citation fits several chapters (must
 * be 0), AI quotes hidden until the re-anchor job places them (must be 0), documents whose AI reading hit the limit of
 * 25 duties in a call (must be 0: extraction may be incomplete) and documents with duty sentences no duty or reason
 * settles yet (must be 0: extraction incomplete, see {@link com.eqomply.rbisimplify.review.DutySentences}).
 */
@Service
public class TrustGate {
    static final double UNDATED_TARGET_PERCENT = 5.0;

    private final ViewService views;
    private final JdbcTemplate jdbc;
    private final TrustBackfill backfill;
    private final com.eqomply.rbisimplify.ai.AiRunLog runs;
    private final com.eqomply.rbisimplify.document.DocumentStatusService statuses;

    public TrustGate(ViewService views, JdbcTemplate jdbc, TrustBackfill backfill, com.eqomply.rbisimplify.ai.AiRunLog runs,
                     com.eqomply.rbisimplify.document.DocumentStatusService statuses) {
        this.views = views; this.jdbc = jdbc; this.backfill = backfill; this.runs = runs; this.statuses = statuses;
    }

    /** The most documents {@link Metrics#documentsCapHitCodes} lists. */
    static final int MAX_CODES = 50;

    /**
     * @param ambiguousCitations           live AI duties whose citation fits paragraphs in several chapters (must be 0)
     * @param hiddenQuotesAwaitingReanchor live AI duties whose quote is hidden until the re-anchor job (must be 0)
     * @param documentsCapHit              documents whose last AI reading hit the 25-duty limit in a call (from the run
     *                                     record's chapter rows; a document with no recorded reading counts when it has
     *                                     exactly 25 live AI duties): their extraction may be incomplete (must be 0)
     * @param autoCheckedLive              live AI duties that pass every automatic check
     * @param documentsIncomplete          documents with at least one open duty sentence (must be 0)
     * @param documentsIncompleteCodes     up to 50 of them
     * @param openDutySentences            duty sentences no duty or reason settles yet
     */
    public record Metrics(int liveObligations, int liveFromNotLiveDocuments, int quotesShownNotVerified,
                          int quotesStored, int quotesVerified, int quotesWaitingForText, List<String> quotesNotInText,
                          int undatedLive, double undatedPercent, double undatedTargetPercent, boolean undatedOnTarget,
                          Map<String, Integer> dueKindsLive, Optional<TrustBackfill.Report> lastBackfill,
                          int ambiguousCitations, int hiddenQuotesAwaitingReanchor, int documentsCapHit,
                          List<String> documentsCapHitCodes, int autoCheckedLive, int documentsIncomplete,
                          List<String> documentsIncompleteCodes, int openDutySentences) {
        /** Without the phase 2 numbers, all of them 0. */
        public Metrics(int liveObligations, int liveFromNotLiveDocuments, int quotesShownNotVerified,
                       int quotesStored, int quotesVerified, int quotesWaitingForText, List<String> quotesNotInText,
                       int undatedLive, double undatedPercent, double undatedTargetPercent, boolean undatedOnTarget,
                       Map<String, Integer> dueKindsLive, Optional<TrustBackfill.Report> lastBackfill,
                       int ambiguousCitations, int hiddenQuotesAwaitingReanchor, int documentsCapHit,
                       List<String> documentsCapHitCodes, int autoCheckedLive) {
            this(liveObligations, liveFromNotLiveDocuments, quotesShownNotVerified, quotesStored, quotesVerified, quotesWaitingForText,
                    quotesNotInText, undatedLive, undatedPercent, undatedTargetPercent, undatedOnTarget, dueKindsLive, lastBackfill,
                    ambiguousCitations, hiddenQuotesAwaitingReanchor, documentsCapHit, documentsCapHitCodes, autoCheckedLive, 0, List.of(), 0);
        }

        /** Without the phase 1 numbers, all of them 0. */
        public Metrics(int liveObligations, int liveFromNotLiveDocuments, int quotesShownNotVerified,
                       int quotesStored, int quotesVerified, int quotesWaitingForText, List<String> quotesNotInText,
                       int undatedLive, double undatedPercent, double undatedTargetPercent, boolean undatedOnTarget,
                       Map<String, Integer> dueKindsLive, Optional<TrustBackfill.Report> lastBackfill) {
            this(liveObligations, liveFromNotLiveDocuments, quotesShownNotVerified, quotesStored, quotesVerified, quotesWaitingForText,
                    quotesNotInText, undatedLive, undatedPercent, undatedTargetPercent, undatedOnTarget, dueKindsLive, lastBackfill,
                    0, 0, 0, List.of(), 0, 0, List.of(), 0);
        }
    }

    /** The gate the weekly email waits for, from today's {@link #metrics()}. */
    public GateState state() {
        return GateState.of(metrics());
    }

    public Metrics metrics() {
        List<ObligationView> register = views.view(Map.of()).obligations();
        int notLive = (int) register.stream().filter(o -> !o.live()).count();
        int shownUnverified = (int) register.stream().filter(o -> o.quote() != null && o.quoteTag() == null).count();
        Map<String, Integer> kinds = new TreeMap<>();
        for (ObligationView o : register) kinds.merge(o.due() == null ? "none" : o.due().kind(), 1, Integer::sum);
        int undated = kinds.getOrDefault(DueKind.UNDATED.dbValue(), 0) + kinds.getOrDefault("none", 0);
        double percent = register.isEmpty() ? 0 : Math.round(1000.0 * undated / register.size()) / 10.0;
        Map<String, Object> q = jdbc.queryForMap("""
                select count(*) filter (where quote is not null) as stored,
                       count(*) filter (where quote is not null and quote_verified) as verified
                  from obligation""");
        int stored = ((Number) q.get("stored")).intValue(), verified = ((Number) q.get("verified")).intValue();
        Set<String> liveCodes = new HashSet<>();
        int auto = 0;
        for (ObligationView o : register) {
            liveCodes.add(o.code());
            if (SourceTag.Kind.AUTO_CHECKED.name().equals(o.sourceTag().kind())) auto++;
        }
        int[] flags = new int[2];
        jdbc.query("select code, citation_ambiguous, awaiting_reanchor from obligation where source = 'ai' and retired_at is null", rs -> {
            if (!liveCodes.contains(rs.getString(1))) return;
            if (rs.getBoolean(2)) flags[0]++;
            if (rs.getBoolean(3)) flags[1]++;
        });
        List<String> capHit = capHit();
        // Only documents that apply today: a withdrawn or unpublished document's open sentences reach no reader.
        Map<Long, com.eqomply.rbisimplify.document.ComputedStatus> live = statuses.all().byId();
        List<String> incomplete = new ArrayList<>();
        int[] open = new int[1];
        jdbc.query("""
                select d.id, d.code, count(*) from duty_sentence s join document d on d.id = s.document_id
                 where s.disposition = 'open' and d.published group by d.id, d.code order by d.code""", rs -> {
            var st = live.get(rs.getLong(1));
            if (st == null || !st.live()) return;
            incomplete.add(rs.getString(2));
            open[0] += rs.getInt(3);
        });
        return new Metrics(register.size(), notLive, shownUnverified, stored, verified, stored - verified, backfill.quotesNotInText(),
                undated, percent, UNDATED_TARGET_PERCENT, percent < UNDATED_TARGET_PERCENT, kinds, backfill.lastRun(),
                flags[0], flags[1], capHit.size(), capHit.stream().limit(MAX_CODES).toList(), auto,
                incomplete.size(), incomplete.stream().limit(MAX_CODES).toList(), open[0]);
    }

    /**
     * Documents whose last recorded reading hit the limit in a call (a chapter, or the one call), and documents read
     * before readings were recorded that hold exactly 25 live AI duties.
     */
    List<String> capHit() {
        Set<String> out = new TreeSet<>(runs.documentsCapHit());
        Set<Long> recorded = runs.documentsWithReading();
        jdbc.query("""
                select d.id, d.code from obligation o join document d on d.id = o.document_id
                 where o.source = 'ai' and o.retired_at is null group by d.id, d.code having count(*) = ?""",
                rs -> { if (!recorded.contains(rs.getLong(1))) out.add(rs.getString(2)); }, AiSimplifyService.MAX_OBLIGATIONS);
        return List.copyOf(out);
    }
}
