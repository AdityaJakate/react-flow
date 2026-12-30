package com.eqomply.rbisimplify.accuracy;

import com.eqomply.rbisimplify.common.TimeConfig;
import com.eqomply.rbisimplify.document.DocumentStatusService;
import com.eqomply.rbisimplify.golden.GoldenScoreService;
import com.eqomply.rbisimplify.obligation.*;
import com.eqomply.rbisimplify.review.ReportKinds;
import com.eqomply.rbisimplify.review.ReviewAudits;
import com.eqomply.rbisimplify.review.SecondCheckPolicy;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.*;
import java.util.*;

/**
 * The public accuracy figures (E8, GET /api/accuracy): the latest hand-check scores, the blind audit's error rate over
 * 30 days, register lines by label, the weekly email's checks, and readers' reports this month. Worked out at most once
 * every 10 minutes and kept. Holds no per-person data: no editor names, no report wording or contacts, only counts and
 * public codes.
 */
@Service
public class PublicAccuracy {
    /** How long the figures are kept before they are worked out again. */
    public static final Duration CACHE_FOR = Duration.ofMinutes(10);

    private final GoldenScoreService scores;
    private final ReviewAudits audits;
    private final TrustGate gate;
    private final ObligationRepository obligations;
    private final DocumentStatusService statuses;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private volatile Figures cached;
    private volatile Instant cachedAt;

    public PublicAccuracy(GoldenScoreService scores, ReviewAudits audits, TrustGate gate, ObligationRepository obligations,
                          DocumentStatusService statuses, JdbcTemplate jdbc, Clock clock) {
        this.scores = scores; this.audits = audits; this.gate = gate; this.obligations = obligations; this.statuses = statuses;
        this.jdbc = jdbc; this.clock = clock;
    }

    /** Scores, percent 0 to 100 with one decimal; null where nothing was measured. */
    public record Scores(Double recall, Double precision, Double citationAccuracy, Double clauseAccuracy, Double spanExact,
                         Double meaningKept, Double dueAgreement) {}

    /** The newest hand-check score: when, over every scored document, and over only the documents read in full. */
    public record Latest(Instant ranAt, Scores overall, Scores completeOnly, int documentsScored) {}

    /** Readers' reports this calendar month (India time): by where they are, and the most common type with its words. */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Reports(int received, int beingChecked, int fixed, int noChange, String topType, String topTypeLabel) {}

    /**
     * The numbers behind the weekly email's checks, as the admin's trust numbers name them, without the backfill details.
     * The codes are documents' and duties' public codes.
     */
    public record GateNumbers(int liveObligations, int liveFromNotLiveDocuments, int quotesShownNotVerified, List<String> quotesNotInText,
                              double undatedPercent, double undatedTargetPercent, boolean undatedOnTarget, int ambiguousCitations,
                              int hiddenQuotesAwaitingReanchor, int documentsCapHit, List<String> documentsCapHitCodes,
                              int documentsIncomplete, List<String> documentsIncompleteCodes, int openDutySentences) {
        static GateNumbers of(TrustGate.Metrics m) {
            return new GateNumbers(m.liveObligations(), m.liveFromNotLiveDocuments(), m.quotesShownNotVerified(), m.quotesNotInText(),
                    m.undatedPercent(), m.undatedTargetPercent(), m.undatedOnTarget(), m.ambiguousCitations(), m.hiddenQuotesAwaitingReanchor(),
                    m.documentsCapHit(), m.documentsCapHitCodes(), m.documentsIncomplete(), m.documentsIncompleteCodes(), m.openDutySentences());
        }
    }

    /**
     * Everything the public page shows. {@code measuredOn}: the day of the newest hand-check score (India time), or the
     * day the figures were worked out before any score; {@code latest}: null before the first score;
     * {@code auditErrorRate30d}: null when nothing was audited in 30 days; {@code computedAt}: when these figures were
     * worked out (they are kept 10 minutes).
     */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Figures(LocalDate measuredOn, Latest latest, Double auditErrorRate30d, int audited30d, Map<String, Integer> linesByLabel,
                          GateState gate, GateNumbers metrics, Reports reportsThisMonth, boolean labelledByAi, Instant computedAt) {}

    /** The figures, worked out again when the kept ones are 10 minutes old. */
    public Figures figures() {
        Instant now = clock.instant();
        Figures f = cached;
        if (f != null && cachedAt != null && cachedAt.plus(CACHE_FOR).isAfter(now)) return f;
        synchronized (this) {
            if (cached != null && cachedAt != null && cachedAt.plus(CACHE_FOR).isAfter(clock.instant())) return cached;
            Figures fresh = compute();
            cached = fresh;
            cachedAt = clock.instant();
            return fresh;
        }
    }

    /** For tests: forget the kept figures. */
    public void forget() { cached = null; cachedAt = null; }

    Figures compute() {
        Instant now = clock.instant();
        Latest latest = scores.latest().map(PublicAccuracy::latest).orElse(null);
        LocalDate measuredOn = latest != null && latest.ranAt() != null ? latest.ranAt().atZone(TimeConfig.INDIA).toLocalDate()
                : now.atZone(TimeConfig.INDIA).toLocalDate();
        int audited = 0, errors = 0;
        for (SecondCheckPolicy.Audits a : audits.auditsByType().values()) { audited += a.audited30(); errors += a.errors30(); }
        Double auditRate = audited == 0 ? null : Math.round(1000.0 * errors / audited) / 10.0;
        TrustGate.Metrics m = gate.metrics();
        return new Figures(measuredOn, latest, auditRate, audited, linesByLabel(), GateState.of(m), GateNumbers.of(m), reportsThisMonth(now),
                scores.setInfo().labelledByAi(), now);
    }

    static Latest latest(JsonNode n) {
        Instant ranAt = n.hasNonNull("ranAt") ? Instant.parse(n.get("ranAt").asText()) : null;
        return new Latest(ranAt, scores(n.get("overall")), scores(n.get("overallComplete")),
                n.has("documents") ? n.get("documents").size() : 0);
    }

    private static Scores scores(JsonNode s) {
        if (s == null || s.isNull()) return null;
        return new Scores(d(s, "recall"), d(s, "precision"), d(s, "citationAccuracy"), d(s, "clauseAccuracy"), d(s, "spanExact"),
                d(s, "meaningKept"), d(s, "dueAgreement"));
    }

    private static Double d(JsonNode s, String k) {
        return s.hasNonNull(k) ? s.get(k).asDouble() : null;
    }

    /** The register's lines (live documents, the entity's duties) by the label readers see, in the page's order. */
    Map<String, Integer> linesByLabel() {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (SourceTag.Kind k : List.of(SourceTag.Kind.REVIEWED, SourceTag.Kind.AUTO_CHECKED, SourceTag.Kind.AI_UNCHECKED,
                SourceTag.Kind.SECOND_CHECK_PENDING, SourceTag.Kind.RBI_TEXT, SourceTag.Kind.OUR_MAPPING)) out.put(k.name(), 0);
        var status = statuses.all();
        for (Obligation o : obligations.findAll()) {
            if (!o.document.published || !Register.counts(o, status.live(o.document))) continue;
            out.merge(SourceTag.of(o).kind().name(), 1, Integer::sum);
        }
        return out;
    }

    /** This calendar month's reports, by where they are, and the most common type (the first of the types on a tie). */
    Reports reportsThisMonth(Instant now) {
        LocalDate first = now.atZone(TimeConfig.INDIA).toLocalDate().withDayOfMonth(1);
        Instant from = first.atStartOfDay(TimeConfig.INDIA).toInstant();
        Map<String, Integer> byStatus = new HashMap<>();
        Map<String, Integer> byType = new HashMap<>();
        jdbc.query("select status, type, count(*) from error_report where created_at >= ? group by 1, 2", rs -> {
            byStatus.merge(rs.getString(1), rs.getInt(3), Integer::sum);
            byType.merge(rs.getString(2), rs.getInt(3), Integer::sum);
        }, java.sql.Timestamp.from(from));
        int received = byStatus.values().stream().mapToInt(Integer::intValue).sum();
        String top = null;
        int topCount = 0;
        for (String t : ReportKinds.TYPES.keySet()) {
            int n = byType.getOrDefault(t, 0);
            if (n > topCount) { top = t; topCount = n; }
        }
        return new Reports(received, byStatus.getOrDefault(ReportKinds.BEING_CHECKED, 0), byStatus.getOrDefault(ReportKinds.FIXED, 0),
                byStatus.getOrDefault(ReportKinds.NO_CHANGE, 0), top, top == null ? null : ReportKinds.TYPES.get(top));
    }
}
