package com.eqomply.rbisimplify.digest;

import com.eqomply.rbisimplify.common.PublicLinks;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Whether the weekly email can run here, and why not. It needs all four: a mail sender (MAIL_HOST), a sender address
 * (MAIL_FROM), the site's public address for links (PUBLIC_BASE_URL) and DIGEST_ENABLED=true.
 */
@Component
public class DigestSettings {
    public static final String DEFAULT_CRON = "0 0 8 * * MON";
    public static final String ZONE = "Asia/Kolkata";

    private final ObjectProvider<JavaMailSender> sender;
    private final PublicLinks links;
    private final boolean enabled;
    private final String from;
    private final String cron;

    public DigestSettings(ObjectProvider<JavaMailSender> sender, PublicLinks links,
                          @Value("${app.digest.enabled:false}") boolean enabled, @Value("${app.mail.from:}") String from,
                          @Value("${app.digest.cron:" + DEFAULT_CRON + "}") String cron) {
        this.sender = sender; this.links = links; this.enabled = enabled; this.from = from == null ? "" : from.strip(); this.cron = cron;
    }

    public Optional<JavaMailSender> sender() { return Optional.ofNullable(sender.getIfAvailable()); }

    public boolean mailConfigured() { return sender().isPresent(); }

    public boolean enabled() { return enabled; }

    public String from() { return from; }

    public String cron() { return cron; }

    public boolean available() { return missing().isEmpty(); }

    /** The settings still to set, by their environment names. */
    public List<String> missing() {
        List<String> out = new ArrayList<>();
        if (!mailConfigured()) out.add("MAIL_HOST");
        if (!StringUtils.hasText(from)) out.add("MAIL_FROM");
        if (!links.isSet()) out.add("PUBLIC_BASE_URL");
        if (!enabled) out.add("DIGEST_ENABLED");
        return out;
    }
}
