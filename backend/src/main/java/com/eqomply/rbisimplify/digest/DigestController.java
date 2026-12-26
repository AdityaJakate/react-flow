package com.eqomply.rbisimplify.digest;

import com.eqomply.rbisimplify.digest.DigestSubscriptions.LinkResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.Map;

/**
 * The weekly email for readers: sign up (double opt-in), confirm, and stop with one click. Links in emails redirect to
 * the frontend's landing pages, on this site only.
 */
@RestController
@RequestMapping("/api/digest")
public class DigestController {
    static final String CONFIRMED = "/digest/confirmed";
    static final String STOPPED = "/digest/stopped";
    static final String INVALID = "?status=invalid";

    private final DigestSubscriptions subscriptions;
    private final DigestSettings settings;

    public DigestController(DigestSubscriptions subscriptions, DigestSettings settings) {
        this.subscriptions = subscriptions; this.settings = settings;
    }

    /** Whether the sign-up card should show. */
    @GetMapping
    public Map<String, Boolean> availability() {
        return Map.of("available", settings.available());
    }

    public record SubscribeRequest(String email, JsonNode profile) {}

    /** Always 202 for a well-formed request: it never says whether the address is known. */
    @PostMapping("/subscribe")
    public ResponseEntity<Void> subscribe(@RequestBody SubscribeRequest body) {
        subscriptions.subscribe(body.email(), body.profile());
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/confirm")
    public ResponseEntity<Void> confirm(@RequestParam(required = false) String token) {
        return redirect(CONFIRMED, subscriptions.confirm(token));
    }

    @GetMapping("/unsubscribe")
    public ResponseEntity<Void> unsubscribeLink(@RequestParam(required = false) String token) {
        return redirect(STOPPED, subscriptions.unsubscribe(token));
    }

    /** RFC 8058 one-click: mail apps post here without cookies. Always 200. */
    @PostMapping("/unsubscribe")
    public Map<String, Object> unsubscribeOneClick(@RequestParam(required = false) String token) {
        subscriptions.unsubscribe(token);
        return Map.of();
    }

    @ExceptionHandler(DigestUnavailableException.class)
    ResponseEntity<Map<String, String>> unavailable(DigestUnavailableException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", e.getMessage()));
    }

    private static ResponseEntity<Void> redirect(String page, LinkResult result) {
        String target = result == LinkResult.DONE ? page : page + INVALID;
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create(target)).build();
    }
}
