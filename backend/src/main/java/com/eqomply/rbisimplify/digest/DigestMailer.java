package com.eqomply.rbisimplify.digest;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.MailException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

/** Sends one {@link OutgoingMail} as a text and HTML alternative, from MAIL_FROM. */
@Service
public class DigestMailer {
    private final DigestSettings settings;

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
}
