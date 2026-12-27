package com.eqomply.rbisimplify.digest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.util.StringUtils;

import java.util.Properties;

/**
 * The SMTP sender, made only when MAIL_HOST is set: without it no JavaMailSender exists and nothing can be sent.
 * (Spring Boot's own mail auto-configuration would start with an empty host, so the settings live under app.mail.)
 */
@Configuration
public class MailConfig {

    /** True when app.mail.host has text. */
    static class MailHostSet implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return StringUtils.hasText(context.getEnvironment().getProperty("app.mail.host"));
        }
    }

    @Bean
    @Conditional(MailHostSet.class)
    JavaMailSender mailSender(@Value("${app.mail.host}") String host, @Value("${app.mail.port:587}") int port,
                              @Value("${app.mail.username:}") String username, @Value("${app.mail.password:}") String password,
                              @Value("${app.mail.starttls:true}") boolean startTls) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(host.strip());
        sender.setPort(port);
        sender.setDefaultEncoding("UTF-8");
        Properties p = sender.getJavaMailProperties();
        if (StringUtils.hasText(username)) {
            sender.setUsername(username);
            sender.setPassword(password);
            p.put("mail.smtp.auth", "true");
        }
        p.put("mail.smtp.starttls.enable", String.valueOf(startTls));
        p.put("mail.smtp.starttls.required", String.valueOf(startTls));
        p.put("mail.smtp.connectiontimeout", "10000");
        p.put("mail.smtp.timeout", "20000");
        p.put("mail.smtp.writetimeout", "20000");
        return sender;
    }
}
