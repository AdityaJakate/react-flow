package com.eqomply.rbisimplify.digest;

import com.eqomply.rbisimplify.common.PublicLinks;
import com.eqomply.rbisimplify.document.TextReadDates;
import com.eqomply.rbisimplify.entitytype.EntityType;
import com.eqomply.rbisimplify.entitytype.EntityTypeRepository;
import com.eqomply.rbisimplify.match.ProfileQuestions;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Sign-up with double opt-in, and one-click stop. A sign-up never says whether an address is already known: a
 * well-formed request is always accepted, and only a new, unthrottled one sends a confirm email.
 */
@Service
public class DigestSubscriptions {
    private static final Logger log = LoggerFactory.getLogger(DigestSubscriptions.class);

    /** A confirm link works for this long; the weekly job deletes pending sign-ups older than this. */
    public static final Duration CONFIRM_WITHIN = Duration.ofDays(7);
    /** No second confirm email to the same address within this time, so the form can't be used to flood an inbox. */
    static final Duration RESEND_AFTER = Duration.ofMinutes(10);
    static final int MAX_PENDING_PER_ADDRESS = 3;
    static final int MAX_PROFILE_CHARS = 4000;
    static final int MAX_PROFILE_FIELDS = 40;

    public enum LinkResult { DONE, INVALID }

    private final DigestSubscriptionRepository subscriptions;
    private final EntityTypeRepository entityTypes;
    private final DigestSettings settings;
    private final DigestMailer mailer;
    private final PublicLinks links;
    private final TextReadDates readDates;
    private final ObjectMapper json;
    private final Clock clock;

    public DigestSubscriptions(DigestSubscriptionRepository subscriptions, EntityTypeRepository entityTypes, DigestSettings settings,
                               DigestMailer mailer, PublicLinks links, TextReadDates readDates, ObjectMapper json, Clock clock) {
        this.subscriptions = subscriptions; this.entityTypes = entityTypes; this.settings = settings; this.mailer = mailer;
        this.links = links; this.readDates = readDates; this.json = json; this.clock = clock;
    }

    /**
     * @throws DigestUnavailableException when mail is not set up here (a 503)
     * @throws IllegalArgumentException for an address or answers of the wrong shape (a 400)
     */
    @Transactional
    public void subscribe(String rawEmail, JsonNode profile) {
        if (!settings.available()) throw new DigestUnavailableException();
        String email = EmailAddress.normalise(rawEmail);
        EntityType type = checkProfile(profile);
        Instant now = clock.instant();
        List<DigestSubscription> known = subscriptions.findByAddress(email);
        if (!shouldSend(known, profile, now)) return;
        DigestSubscription s = new DigestSubscription();
        s.email = email; s.profile = profile.deepCopy(); s.status = DigestStatus.PENDING; s.createdAt = now;
        s.confirmToken = DigestTokens.generate();
        s.unsubscribeToken = DigestTokens.generate();
        subscriptions.save(s);
        try {
            mailer.send(DigestEmails.confirm(email, type.name, links.withParam("/api/digest/confirm", "token", s.confirmToken),
                    readDates.latest()));
        } catch (MailException e) {
            // The reader is told nothing either way; the pending row is deleted after 7 days.
            log.warn("Weekly email: the confirm email could not be sent: {}", e.getMessage());
        }
    }

    /** Throttled: a sign-up in the last 10 minutes, too many waiting, or the same answers already active. */
    static boolean shouldSend(List<DigestSubscription> known, JsonNode profile, Instant now) {
        long pending = known.stream().filter(s -> s.status == DigestStatus.PENDING).count();
        boolean recent = known.stream().anyMatch(s -> s.createdAt != null && s.createdAt.isAfter(now.minus(RESEND_AFTER)));
        boolean same = known.stream().anyMatch(s -> s.status == DigestStatus.ACTIVE && profile.equals(s.profile));
        return !recent && !same && pending < MAX_PENDING_PER_ADDRESS;
    }

    private EntityType checkProfile(JsonNode profile) {
        if (profile == null || !profile.isObject()) throw new IllegalArgumentException("Choose your entity type first.");
        if (profile.size() > MAX_PROFILE_FIELDS || profile.toString().length() > MAX_PROFILE_CHARS)
            throw new IllegalArgumentException("These answers are too long to store.");
        JsonNode code = profile.get(ProfileQuestions.ENTITY_TYPE);
        if (code == null || !code.isTextual()) throw new IllegalArgumentException("Choose your entity type first.");
        return entityTypes.findByCode(code.asText())
                .orElseThrow(() -> new IllegalArgumentException("No entity type has the code " + code.asText() + "."));
    }

    /** Opens a confirm link: a pending sign-up under 7 days old becomes active; an active one stays so. */
    @Transactional
    public LinkResult confirm(String token) {
        if (!DigestTokens.wellFormed(token)) return LinkResult.INVALID;
        return subscriptions.findByConfirmToken(token)
                .filter(s -> DigestTokens.matches(s.confirmToken, token))
                .map(s -> {
                    if (s.status == DigestStatus.ACTIVE) return LinkResult.DONE;
                    if (s.status != DigestStatus.PENDING || s.createdAt.isBefore(clock.instant().minus(CONFIRM_WITHIN)))
                        return LinkResult.INVALID;
                    s.status = DigestStatus.ACTIVE;
                    s.confirmedAt = clock.instant();
                    return LinkResult.DONE;
                }).orElse(LinkResult.INVALID);
    }

    /** One click: the subscription stops at once, whatever its state. */
    @Transactional
    public LinkResult unsubscribe(String token) {
        if (!DigestTokens.wellFormed(token)) return LinkResult.INVALID;
        return subscriptions.findByUnsubscribeToken(token)
                .filter(s -> DigestTokens.matches(s.unsubscribeToken, token))
                .map(s -> {
                    s.status = DigestStatus.UNSUBSCRIBED;
                    return LinkResult.DONE;
                }).orElse(LinkResult.INVALID);
    }
}
