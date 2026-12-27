package com.eqomply.rbisimplify.digest;

import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** A mail sender for tests: builds real MIME messages and keeps them, never connecting to a server. */
public class FakeMailSender extends JavaMailSenderImpl {
    public final List<MimeMessage> sent = new CopyOnWriteArrayList<>();
    public volatile boolean fail;

    @Override
    protected void doSend(MimeMessage[] messages, Object[] originals) {
        if (fail) throw new MailSendException("test: mail server refused");
        try {
            for (MimeMessage m : messages) m.saveChanges(); // as a real send does: sets the content type headers
        } catch (jakarta.mail.MessagingException e) {
            throw new MailSendException("test: could not finish the message", e);
        }
        sent.addAll(List.of(messages));
    }

    public List<MimeMessage> drain() {
        List<MimeMessage> out = new ArrayList<>(sent);
        sent.clear();
        return out;
    }
}
