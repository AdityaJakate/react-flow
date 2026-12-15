package com.eqomply.rbisimplify.admin;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthenticationManager auth;
    private final SecurityContextRepository repo;

    public AuthController(AuthenticationManager auth, SecurityContextRepository repo) { this.auth = auth; this.repo = repo; }

    public record Login(@NotBlank String username, @NotBlank String password) {}

    /** Calling this sets the XSRF-TOKEN cookie that every later POST, PUT and DELETE must echo back. */
    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) { return Map.of("header", token.getHeaderName(), "token", token.getToken()); }

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me(Authentication a) {
        if (a == null || !a.isAuthenticated()) return ResponseEntity.status(401).body(Map.of("signedIn", false));
        return ResponseEntity.ok(Map.of("signedIn", true, "username", a.getName()));
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody Login body, HttpServletRequest req, HttpServletResponse res) {
        try {
            Authentication a = auth.authenticate(new UsernamePasswordAuthenticationToken(body.username(), body.password()));
            req.getSession(true);
            req.changeSessionId();
            SecurityContext ctx = SecurityContextHolder.createEmptyContext();
            ctx.setAuthentication(a);
            SecurityContextHolder.setContext(ctx);
            repo.saveContext(ctx, req, res);
            return ResponseEntity.ok(Map.of("signedIn", true, "username", a.getName()));
        } catch (AuthenticationException e) {
            return ResponseEntity.status(401).body(Map.of("signedIn", false, "error", "Wrong username or password"));
        }
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest req) {
        var s = req.getSession(false);
        if (s != null) s.invalidate();
        SecurityContextHolder.clearContext();
        return Map.of("signedIn", false);
    }
}
