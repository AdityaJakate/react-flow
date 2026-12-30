package com.eqomply.rbisimplify.digest;

import com.eqomply.rbisimplify.document.TextReadDates;
import com.eqomply.rbisimplify.entitytype.EntityType;
import com.eqomply.rbisimplify.entitytype.EntityTypeRepository;
import com.eqomply.rbisimplify.match.ProfileQuestions;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Sign-up with double opt-in, and one-click stop. A sign-up never says whether an address is already known: a
 * well-formed request is always accepted, and only a new, unthrottled one sends a confirm email.
 */
@Service
public class DigestSubscriptions {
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
    private final DigestLinks links;
    private final TextReadDates readDates;
    private final Clock clock;

    public DigestSubscriptions(DigestSubscriptionRepository subscriptions, EntityTypeRepository entityTypes, DigestSettings settings,
                               DigestMailer mailer, DigestLinks links, TextReadDates readDates, Clock clock) {
        this.subscriptions = subscriptions; this.entityTypes = entityTypes; this.settings = settings; this.mailer = mailer;
        this.links = links; this.readDates = readDates; this.clock = clock;
    }

    /**
     * @throws DigestUnavailableException when mail is not set up here (a 503)
     * @throws IllegalArgumentException for an address or answers of the wrong shape (a 400)
     */
    @Transactional
    public void subscribe(String rawEmail, JsonNode profile) {
        subscribe(rawEmail, profile, null);
    }

    /** {@code termsVersion}: the short terms the reader was shown, kept on the subscription; null when not sent. */
    @Transactional
    public void subscribe(String rawEmail, JsonNode profile, String termsVersion) {
        if (!settings.available()) throw new DigestUnavailableException();
        String terms = termsVersion == null || termsVersion.isBlank() ? null : termsVersion.strip();
        if (terms != null && terms.length() > 20) throw new IllegalArgumentException("termsVersion is at most 20 characters.");
        String email = EmailAddress.normalise(rawEmail);
        EntityType type = checkProfile(profile);
        ObjectNode answers = answersOnly(profile, type.attributeSchema);
        Instant now = clock.instant();
        List<DigestSubscription> known = subscriptions.findByAddress(email);
        if (!shouldSend(known, answers, now)) return;
        DigestSubscription s = new DigestSubscription();
        s.email = email; s.profile = answers; s.status = DigestStatus.PENDING; s.createdAt = now; s.termsVersion = terms;
        s.confirmToken = DigestTokens.generate();
        s.unsubscribeToken = DigestTokens.generate();
        subscriptions.save(s);
        // After commit and in the background, so the answer takes as long for a known address as for a new one. A
        // failure is only logged: the reader is told nothing either way, and the pending row goes after 7 days.
        mailer.sendAfterCommit(DigestEmails.confirm(email, type.name, links.confirmPage(s.confirmToken), readDates.latest()),
                "confirm email");
    }

    /** Throttled: a sign-up in the last 10 minutes, too many waiting, or the same answers already active. */
    static boolean shouldSend(List<DigestSubscription> known, JsonNode profile, Instant now) {
        long pending = known.stream().filter(s -> s.status == DigestStatus.PENDING).count();
        boolean recent = known.stream().anyMatch(s -> s.createdAt != null && s.createdAt.isAfter(now.minus(RESEND_AFTER)));
        boolean same = known.stream().anyMatch(s -> s.status == DigestStatus.ACTIVE && profile.equals(s.profile));
        return !recent && !same && pending < MAX_PENDING_PER_ADDRESS;
    }

    /**
     * Only the setup answers: the entity type and the type's own questions, each a plain value or a list of plain
     * values. Anything else sent with them (other keys, nested objects) is dropped, so nothing else about the reader
     * can be stored. Pure.
     */
    static ObjectNode answersOnly(JsonNode profile, JsonNode schema) {
        Set<String> keys = new HashSet<>(Set.of(ProfileQuestions.ENTITY_TYPE));
        if (schema != null) for (JsonNode f : schema.path("fields")) if (f.path("key").isTextual()) keys.add(f.path("key").asText());
        ObjectNode out = JsonNodeFactory.instance.objectNode();
        profile.fields().forEachRemaining(e -> {
            JsonNode v = e.getValue();
            if (!keys.contains(e.getKey())) return;
            if (v.isValueNode() && !v.isNull()) out.set(e.getKey(), v.deepCopy());
            else if (v.isArray()) {
                ArrayNode values = out.putArray(e.getKey());
                v.forEach(x -> { if (x.isValueNode() && !x.isNull()) values.add(x.deepCopy()); });
            }
        });
        return out;
    }

    private EntityType checkProfile(JsonNode profile) {
        if (profile == null || !profile.isObject()) throw new IllegalArgumentException("Choose your entity type first.");
        if (profile.size() > MAX_PROFILE_FIELDS || profile.toString().length() > MAX_PROFILE_CHARS)
            throw new IllegalArgumentException("These answers are too long to store.");
        JsonNode code = profile.get(ProfileQuestions.ENTITY_TYPE);
        if (code == null || !code.isTextual()) throw new IllegalArgumentException("Choose your entity type first.");
        return entityTypes.findByCode(code.asText()).orElseThrow(() -> EntityTypeRepository.unknownCode(code.asText()));
    }

    /**
     * The reader pressed Confirm on the page their confirm link opened: a pending sign-up under 7 days old becomes
     * active; an active one stays so.
     */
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

    /** Stop (the stop page's button, or a mail app's one-click POST): the subscription stops at once, whatever its state. */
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
