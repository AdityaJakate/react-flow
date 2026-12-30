package com.eqomply.rbisimplify.digest;

import com.eqomply.rbisimplify.digest.DigestSubscriptions.LinkResult;
import com.eqomply.rbisimplify.obligation.GateState;
import com.eqomply.rbisimplify.obligation.RecentGateState;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Map;

/**
 * The weekly email for readers: sign up (double opt-in), confirm, and stop. Every change is a POST: mail scanners open
 * the links in an email by themselves, so the emails link to the site's confirm and stop pages, whose button posts
 * here. The GET links of emails sent before that change only redirect to those pages (on this site) and change nothing.
 */
@RestController
@RequestMapping("/api/digest")
public class DigestController {
    private final DigestSubscriptions subscriptions;
    private final DigestSettings settings;
    private final RecentGateState gate;

    public DigestController(DigestSubscriptions subscriptions, DigestSettings settings, RecentGateState gate) {
        this.subscriptions = subscriptions; this.settings = settings; this.gate = gate;
    }

    /** {@code gate}: whether the register's checks are met, so the card can say emails wait for them. */
    public record DigestAvailability(boolean available, GateState gate) {}

    /** {@code status}: "confirmed" or "invalid" (unknown, expired or stopped). */
    public record ConfirmResult(String status) {
        static final ConfirmResult CONFIRMED = new ConfirmResult("confirmed");
        static final ConfirmResult INVALID = new ConfirmResult("invalid");
    }

    /** Whether the sign-up card should show, and the trust gate as of the last few minutes. */
    @GetMapping
    public DigestAvailability availability() {
        return new DigestAvailability(settings.available(), gate.get());
    }

    /** {@code termsVersion}: the version of the short terms of use the reader was shown, if any ({@link com.eqomply.rbisimplify.common.TermsOfUse}). */
    public record SubscribeRequest(String email, JsonNode profile, String termsVersion) {}

    /** Always 202 for a well-formed request: it never says whether the address is known. */
    @PostMapping("/subscribe")
    public ResponseEntity<Void> subscribe(@RequestBody SubscribeRequest body) {
        subscriptions.subscribe(body.email(), body.profile(), body.termsVersion());
        return ResponseEntity.accepted().build();
    }

    /** The confirm page's button. */
    @PostMapping("/confirm")
    public ConfirmResult confirm(@RequestParam(required = false) String token) {
        return subscriptions.confirm(token) == LinkResult.DONE ? ConfirmResult.CONFIRMED : ConfirmResult.INVALID;
    }

    /** A confirm link from an older email: to the confirm page, changing nothing. */
    @GetMapping("/confirm")
    public ResponseEntity<Void> confirmLink(@RequestParam(required = false) String token) {
        return toPage(DigestLinks.CONFIRM_PAGE, token);
    }

    /** A stop link from an older email, or the List-Unsubscribe address opened in a browser: to the stop page, changing nothing. */
    @GetMapping("/unsubscribe")
    public ResponseEntity<Void> unsubscribeLink(@RequestParam(required = false) String token) {
        return toPage(DigestLinks.STOP_PAGE, token);
    }

    /** The stop page's button, and RFC 8058 one-click: mail apps post here without cookies. Always 200. */
    @PostMapping("/unsubscribe")
    public Map<String, Object> unsubscribeOneClick(@RequestParam(required = false) String token) {
        subscriptions.unsubscribe(token);
        return Map.of();
    }

    @ExceptionHandler(DigestUnavailableException.class)
    ResponseEntity<Map<String, String>> unavailable(DigestUnavailableException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", e.getMessage()));
    }

    /**
     * A redirect to one of the site's pages (a relative address, so never to another site), carrying the token only
     * when it has a token's shape; without one the page says the link doesn't work.
     */
    static ResponseEntity<Void> toPage(String page, String token) {
        UriComponentsBuilder target = UriComponentsBuilder.fromPath(page);
        if (DigestTokens.wellFormed(token)) target.queryParam(DigestLinks.TOKEN, token);
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create(target.build().toUriString())).build();
    }
}
