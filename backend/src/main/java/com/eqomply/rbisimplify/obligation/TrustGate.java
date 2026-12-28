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
 * be 0), AI quotes hidden until the re-anchor job places them (must be 0), and, reported only for now, documents whose
 * AI reading stopped at the limit of 25 duties (extraction may be incomplete).
 */
@Service
public class TrustGate {
    static final double UNDATED_TARGET_PERCENT = 5.0;

    private final ViewService views;
    private final JdbcTemplate jdbc;
    private final TrustBackfill backfill;

    public TrustGate(ViewService views, JdbcTemplate jdbc, TrustBackfill backfill) {
        this.views = views; this.jdbc = jdbc; this.backfill = backfill;
    }

    /** The most documents {@link Metrics#documentsCapHitCodes} lists. */
    static final int MAX_CODES = 50;

    /**
     * @param ambiguousCitations           live AI duties whose citation fits paragraphs in several chapters (must be 0)
     * @param hiddenQuotesAwaitingReanchor live AI duties whose quote is hidden until the re-anchor job (must be 0)
     * @param documentsCapHit              documents with exactly 25 live AI duties: their extraction may be incomplete
     * @param autoCheckedLive              live AI duties that pass every automatic check
     */
    public record Metrics(int liveObligations, int liveFromNotLiveDocuments, int quotesShownNotVerified,
                          int quotesStored, int quotesVerified, int quotesWaitingForText, List<String> quotesNotInText,
                          int undatedLive, double undatedPercent, double undatedTargetPercent, boolean undatedOnTarget,
                          Map<String, Integer> dueKindsLive, Optional<TrustBackfill.Report> lastBackfill,
                          int ambiguousCitations, int hiddenQuotesAwaitingReanchor, int documentsCapHit,
                          List<String> documentsCapHitCodes, int autoCheckedLive) {
        /** Without the phase 1 numbers, all of them 0. */
        public Metrics(int liveObligations, int liveFromNotLiveDocuments, int quotesShownNotVerified,
                       int quotesStored, int quotesVerified, int quotesWaitingForText, List<String> quotesNotInText,
                       int undatedLive, double undatedPercent, double undatedTargetPercent, boolean undatedOnTarget,
                       Map<String, Integer> dueKindsLive, Optional<TrustBackfill.Report> lastBackfill) {
            this(liveObligations, liveFromNotLiveDocuments, quotesShownNotVerified, quotesStored, quotesVerified, quotesWaitingForText,
                    quotesNotInText, undatedLive, undatedPercent, undatedTargetPercent, undatedOnTarget, dueKindsLive, lastBackfill,
                    0, 0, 0, List.of(), 0);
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
        List<String> capHit = jdbc.queryForList("""
                select d.code from obligation o join document d on d.id = o.document_id
                 where o.source = 'ai' and o.retired_at is null group by d.code having count(*) = ? order by d.code""",
                String.class, AiSimplifyService.MAX_OBLIGATIONS);
        return new Metrics(register.size(), notLive, shownUnverified, stored, verified, stored - verified, backfill.quotesNotInText(),
                undated, percent, UNDATED_TARGET_PERCENT, percent < UNDATED_TARGET_PERCENT, kinds, backfill.lastRun(),
                flags[0], flags[1], capHit.size(), capHit.stream().limit(MAX_CODES).toList(), auto);
    }
}
