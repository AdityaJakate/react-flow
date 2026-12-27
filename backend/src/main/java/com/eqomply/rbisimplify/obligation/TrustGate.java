package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.document.Dtos.ObligationView;
import com.eqomply.rbisimplify.document.ViewService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Whether the register can be trusted, as numbers: obligations of documents that no longer apply (must be 0),
 * quotes shown that are not RBI's words (must be 0), stored quotes the cited text does not contain (must be none),
 * and the share of live obligations with no date (target under 5%).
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

    public record Metrics(int liveObligations, int liveFromNotLiveDocuments, int quotesShownNotVerified,
                          int quotesStored, int quotesVerified, int quotesWaitingForText, List<String> quotesNotInText,
                          int undatedLive, double undatedPercent, double undatedTargetPercent, boolean undatedOnTarget,
                          Map<String, Integer> dueKindsLive, Optional<TrustBackfill.Report> lastBackfill) {}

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
        return new Metrics(register.size(), notLive, shownUnverified, stored, verified, stored - verified, backfill.quotesNotInText(),
                undated, percent, UNDATED_TARGET_PERCENT, percent < UNDATED_TARGET_PERCENT, kinds, backfill.lastRun());
    }
}
