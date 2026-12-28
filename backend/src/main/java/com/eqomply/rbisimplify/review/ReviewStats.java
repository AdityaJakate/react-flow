package com.eqomply.rbisimplify.review;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * How reliable each duty type's review is: lines accepted, audited and found wrong, its second-check mode, and whether
 * batch accept is on. Also the queue of verdicts waiting for a second editor.
 */
@Service
@Transactional(readOnly = true)
public class ReviewStats {
    static final int MAX_PAGE = 100;
    static final String ONE_EDITOR = "Only one editor account exists, so these lines stay pending until a second editor signs in.";

    private final JdbcTemplate jdbc;
    private final ReviewAudits audits;
    private final ReviewQueue queue;

    public ReviewStats(JdbcTemplate jdbc, ReviewAudits audits, ReviewQueue queue) {
        this.jdbc = jdbc; this.audits = audits; this.queue = queue;
    }

    public record TypeStats(String dutyType, int accepted, int audited, int auditErrors, Double errorRate, int audited30, int errors30,
                            Double errorRate30, String mode, int pendingSecondChecks, String why) {}

    public record BatchStats(boolean enabled, int batchesAccepted, int audited30, int errors30, Double errorRate30, String reason) {}

    public record Rules(int auditPercent, int highRiskAuditPercent, int batchAuditPercent, int sampleAfterAudited,
                        double maxErrorRatePercent, double batchMaxErrorRatePercent) {
        static final Rules NOW = new Rules(AuditSampler.ACCEPTED_PERCENT, AuditSampler.HIGH_RISK_PERCENT, AuditSampler.BATCH_PERCENT,
                SecondCheckPolicy.SAMPLE_AFTER_AUDITED, SecondCheckPolicy.MAX_ERROR_RATE, BatchRules.MAX_ERROR_RATE);
    }

    public record Stats(long editors, List<TypeStats> types, BatchStats batch, long openAudits, Rules rules) {}

    public Stats stats() {
        Map<String, Integer> accepted = byType("""
                select coalesce(o.duty_type, 'unsorted'), count(*) from obligation_review r join obligation o on o.code = r.obligation_code
                 where r.verdict in ('accept', 'edit', 'add') group by 1""");
        Map<String, Integer> pending = byType("""
                select coalesce(duty_type, 'unsorted'), count(*) from obligation where second_check = 'pending' and retired_at is null group by 1""");
        List<TypeStats> types = new ArrayList<>();
        audits.auditsByType().forEach((type, a) -> {
            SecondCheckPolicy.Decision d = SecondCheckPolicy.mode(a);
            types.add(new TypeStats(type, accepted.getOrDefault(type, 0), a.audited(), a.errors(), a.errorRate(), a.audited30(), a.errors30(),
                    a.errorRate30(), d.mode().value, pending.getOrDefault(type, 0), d.why()));
        });
        int[] b = audits.batchAudits30();
        Integer batches = jdbc.queryForObject("select count(distinct batch_id) from obligation_review where batch_id is not null", Integer.class);
        String off = BatchRules.offBecause(b[0], b[1]);
        Long open = jdbc.queryForObject("select count(*) from obligation_audit where status = 'open'", Long.class);
        return new Stats(audits.editors(), types, new BatchStats(off == null, batches == null ? 0 : batches, b[0], b[1],
                SecondCheckPolicy.rate(b[1], b[0]), off), open == null ? 0 : open, Rules.NOW);
    }

    private Map<String, Integer> byType(String sql) {
        Map<String, Integer> out = new HashMap<>();
        jdbc.query(sql, rs -> { out.put(rs.getString(1), rs.getInt(2)); });
        return out;
    }

    /** {@code yours}: lines waiting for a second check that this editor's verdict made, which they can't check. */
    public record SecondCheckPage(List<ReviewQueue.ReviewItem> items, int page, int size, long total, long yours, long editors, String note) {}

    /** Lines waiting for a second check by someone other than {@code editor}, oldest first. */
    public SecondCheckPage secondChecks(String editor, int page, int size) {
        int n = Math.max(1, Math.min(size, MAX_PAGE));
        int p = Math.max(0, page);
        List<String> codes = jdbc.queryForList("""
                select code from obligation where second_check = 'pending' and retired_at is null and second_check_from is distinct from ?
                 order by second_check_at, id""", String.class, editor);
        Long yours = jdbc.queryForObject("select count(*) from obligation where second_check = 'pending' and retired_at is null and second_check_from = ?",
                Long.class, editor);
        List<ReviewQueue.ReviewItem> items = codes.stream().skip((long) p * n).limit(n).map(queue::item).toList();
        long editors = audits.editors();
        return new SecondCheckPage(items, p, n, codes.size(), yours == null ? 0 : yours, editors, editors < 2 ? ONE_EDITOR : null);
    }
}
