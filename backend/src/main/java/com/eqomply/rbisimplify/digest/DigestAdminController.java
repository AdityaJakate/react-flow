package com.eqomply.rbisimplify.digest;

import com.eqomply.rbisimplify.obligation.GateState;
import com.eqomply.rbisimplify.obligation.RecentGateState;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The weekly email's state for editors: whether it can run, how many readers are in each state, the last run, and the
 * trust gate as of the last ten minutes (the run itself always checks it afresh).
 */
@RestController
public class DigestAdminController {
    private final DigestSettings settings;
    private final DigestSubscriptionRepository subscriptions;
    private final DigestJob job;
    private final RecentGateState gate;

    public DigestAdminController(DigestSettings settings, DigestSubscriptionRepository subscriptions, DigestJob job, RecentGateState gate) {
        this.settings = settings; this.subscriptions = subscriptions; this.job = job; this.gate = gate;
    }

    public record Counts(long pending, long active, long unsubscribed) {}

    /** {@code missing}: settings still to set, by environment name (MAIL_HOST, MAIL_FROM, PUBLIC_BASE_URL, DIGEST_ENABLED). */
    public record DigestAdminView(boolean available, boolean mailConfigured, boolean enabled, List<String> missing, String cron,
                                  String zone, Counts counts, DigestJob.RunReport lastRun, GateState gate) {}

    @GetMapping("/api/admin/digest")
    public DigestAdminView status() {
        return new DigestAdminView(settings.available(), settings.mailConfigured(), settings.enabled(), settings.missing(),
                settings.cron(), DigestSettings.ZONE,
                new Counts(subscriptions.countByStatus(DigestStatus.PENDING), subscriptions.countByStatus(DigestStatus.ACTIVE),
                        subscriptions.countByStatus(DigestStatus.UNSUBSCRIBED)),
                job.lastRun().orElse(null), gate.get());
    }
}
