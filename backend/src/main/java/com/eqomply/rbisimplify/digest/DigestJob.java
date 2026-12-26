package com.eqomply.rbisimplify.digest;

import com.eqomply.rbisimplify.common.PublicLinks;
import com.eqomply.rbisimplify.obligation.GateState;
import com.eqomply.rbisimplify.obligation.TrustGate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The weekly run (Monday 08:00 IST by default): deletes sign-ups never confirmed within 7 days and stopped ones, then
 * sends each active reader their week, skipping readers with nothing new. It sends nothing while the trust gate is
 * not met, and records why, for the admin.
 */
@Service
public class DigestJob {
    private static final Logger log = LoggerFactory.getLogger(DigestJob.class);

    public enum Outcome { SENT, GATE_UNMET, OFF }

    /** What the last run did. {@code reason}: why it sent nothing (OFF or GATE_UNMET). */
    public record RunReport(Instant ranAt, String outcome, String reason, int sent, int nothingNew, int failed,
                            int pendingDeleted, int unsubscribedDeleted) {}

    private final DigestSubscriptionRepository subscriptions;
    private final DigestSettings settings;
    private final DigestComposer composer;
    private final DigestMailer mailer;
    private final TrustGate gate;
    private final PublicLinks links;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final AtomicReference<RunReport> last = new AtomicReference<>();

    public DigestJob(DigestSubscriptionRepository subscriptions, DigestSettings settings, DigestComposer composer,
                     DigestMailer mailer, TrustGate gate, PublicLinks links, TransactionTemplate tx, Clock clock) {
        this.subscriptions = subscriptions; this.settings = settings; this.composer = composer; this.mailer = mailer;
        this.gate = gate; this.links = links; this.tx = tx; this.clock = clock;
    }

    @Scheduled(cron = "${app.digest.cron:" + DigestSettings.DEFAULT_CRON + "}", zone = DigestSettings.ZONE)
    public void scheduled() {
        runNow();
    }

    /** One run now. Public for the admin's job buttons. */
    public synchronized RunReport runNow() {
        Instant started = clock.instant();
        int[] deleted = tx.execute(t -> new int[]{
                subscriptions.deleteByStatusCreatedBefore(DigestStatus.PENDING, started.minus(DigestSubscriptions.CONFIRM_WITHIN)),
                subscriptions.deleteByStatus(DigestStatus.UNSUBSCRIBED)});
        RunReport report;
        if (!settings.available()) {
            report = new RunReport(started, outcome(Outcome.OFF), "Not set up: " + String.join(", ", settings.missing()) + ".",
                    0, 0, 0, deleted[0], deleted[1]);
        } else {
            GateState g = gate.state();
            report = g.met() ? send(started, deleted)
                    : new RunReport(started, outcome(Outcome.GATE_UNMET), g.line(), 0, 0, 0, deleted[0], deleted[1]);
        }
        if (Outcome.GATE_UNMET.name().equalsIgnoreCase(report.outcome()))
            log.warn("Weekly email: nothing sent because the trust gate is not met. {}", report.reason());
        else log.info("Weekly email: {}", report);
        last.set(report);
        return report;
    }

    private RunReport send(Instant started, int[] deleted) {
        DigestComposer.Run run = composer.startRun();
        int sent = 0, nothingNew = 0, failed = 0;
        for (DigestSubscription s : subscriptions.findByStatusOrderById(DigestStatus.ACTIVE)) {
            Digest d = run.compose(s.profile, s.changesSince(), s.lastSentAt);
            if (d.nothingNew()) { nothingNew++; continue; }
            try {
                mailer.send(DigestEmails.digest(s.email, d, links.withParam("/api/digest/unsubscribe", "token", s.unsubscribeToken)));
                // The run's start, so a change made while it runs goes in next week's email rather than nowhere.
                tx.executeWithoutResult(t -> subscriptions.markSent(s.id, started));
                sent++;
            } catch (MailException e) {
                failed++;
                log.warn("Weekly email: one email could not be sent: {}", e.getMessage());
            }
        }
        return new RunReport(started, outcome(Outcome.SENT), null, sent, nothingNew, failed, deleted[0], deleted[1]);
    }

    private static String outcome(Outcome o) {
        return o.name().toLowerCase(java.util.Locale.ROOT);
    }

    public Optional<RunReport> lastRun() {
        return Optional.ofNullable(last.get());
    }
}
