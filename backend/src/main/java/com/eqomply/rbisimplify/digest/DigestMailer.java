package com.eqomply.rbisimplify.digest;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.mail.MailException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Sends one {@link OutgoingMail} as a text and HTML alternative, from MAIL_FROM: now ({@link #send}, for the weekly
 * run, which counts failures) or after the caller's transaction commits, on one background worker
 * ({@link #sendAfterCommit}, for sign-ups). The background send keeps the SMTP round trip out of the request, so a
 * sign-up for a new address takes as long as one for a known address, and out of the database transaction.
 */
@Service
public class DigestMailer implements DisposableBean {
    private static final Logger log = LoggerFactory.getLogger(DigestMailer.class);

    private final DigestSettings settings;
    /** One worker, so sign-up emails go one at a time, in order. */
    private final ExecutorService worker = Executors.newSingleThreadExecutor(Thread.ofVirtual().name("digest-mail").factory());

    public DigestMailer(DigestSettings settings) { this.settings = settings; }

    /**
     * @throws IllegalStateException when mail is not set up
     * @throws MailException when the mail server refuses it
     */
    public void send(OutgoingMail mail) {
        JavaMailSender sender = settings.sender().orElseThrow(() -> new IllegalStateException("Mail is not set up (MAIL_HOST)."));
        MimeMessage message = sender.createMimeMessage();
        try {
            MimeMessageHelper h = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            h.setFrom(settings.from());
            h.setTo(mail.to());
            h.setSubject(mail.subject());
            h.setText(mail.text(), mail.html());
            for (var e : mail.headers().entrySet()) message.setHeader(e.getKey(), e.getValue());
        } catch (MessagingException e) {
            throw new MailPreparationException("Could not build the email", e);
        }
        sender.send(message);
    }

    /**
     * Sends in the background once the current transaction commits (at once when there is none); nothing is sent when
     * it rolls back. A failure is logged with {@code what} and never reaches the caller.
     */
    public void sendAfterCommit(OutgoingMail mail, String what) {
        Runnable task = () -> {
            try {
                send(mail);
            } catch (RuntimeException e) {
                log.warn("Weekly email: the {} could not be sent: {}", what, e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { worker.execute(task); }
            });
        } else {
            worker.execute(task);
        }
    }

    /** Waits until every background send queued so far is done. For tests. */
    public boolean awaitIdle(Duration timeout) {
        try {
            worker.submit(() -> {}).get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException | TimeoutException e) {
            return false;
        }
    }

    /** Lets queued sign-up emails go before the app stops, for up to 30 seconds. */
    @Override
    public void destroy() throws InterruptedException {
        worker.shutdown();
        if (!worker.awaitTermination(30, TimeUnit.SECONDS)) worker.shutdownNow();
    }
}
