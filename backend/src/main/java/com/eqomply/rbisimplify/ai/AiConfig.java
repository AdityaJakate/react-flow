package com.eqomply.rbisimplify.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;

/**
 * Picks the AI provider once, at startup, from the keys that are set. A wrong setting turns the AI step off with a
 * reason the admin page shows; it never stops the site from starting. Settings are named in messages, never valued.
 */
@Configuration
public class AiConfig {
    private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

    @Bean
    Simplifier simplifier(AiProperties props) {
        Simplifier s = pick(props);
        if (s.available()) log.info("AI step uses {} ({})", s.provider(), s.model());
        else log.warn("AI step is off: {}", s.problem());
        return s;
    }

    /** A simplifier that can't be called, carrying the reason. */
    record Off(String provider, String model, String problem) implements Simplifier {
        @Override public boolean available() { return false; }
        @Override public Answer simplify(String system, String user) { throw new IllegalStateException(problem); }
        @Override public Reply<DutyPassResult> fillDuties(String system, String user) { throw new IllegalStateException(problem); }
    }

    static Simplifier pick(AiProperties props) {
        String chosen = props.getProvider().replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
        boolean claudeReady = !props.getApiKey().isBlank();

        if (chosen.isEmpty()) {
            // The order is the list's: Claude first, then the providers as application.yml lists them.
            if (claudeReady) return new ClaudeSimplifier(props);
            for (AiProperties.Provider p : props.getProviders()) if (p.ready()) return build(p, props);
            for (AiProperties.Provider p : props.getProviders()) {
                if (!p.apiKey().isEmpty()) return new Off(p.name(), p.model(), prefix(p) + "_API_KEY is set, but " + missing(p) + " is empty.");
            }
            return new Off("", "", "No API key is set.");
        }

        if (chosen.equals("claude")) {
            return claudeReady ? new ClaudeSimplifier(props)
                    : new Off("claude", props.getModel(), "AI_PROVIDER is claude, but ANTHROPIC_API_KEY is empty.");
        }
        Optional<AiProperties.Provider> p = props.getProviders().stream().filter(x -> x.name().equalsIgnoreCase(chosen)).findFirst();
        if (p.isEmpty()) return new Off(chosen, "", "AI_PROVIDER is " + chosen + ", which isn't a known provider.");
        if (!p.get().ready()) return new Off(p.get().name(), p.get().model(), "AI_PROVIDER is " + chosen + ", but " + missing(p.get()) + " is empty.");
        return build(p.get(), props);
    }

    private static Simplifier build(AiProperties.Provider p, AiProperties props) {
        try {
            URI u = URI.create(p.baseUrl());
            if (u.getScheme() == null || u.getHost() == null) throw new IllegalArgumentException();
        } catch (IllegalArgumentException e) {
            return new Off(p.name(), p.model(), prefix(p) + "_BASE_URL isn't a valid address.");
        }
        // The same timeouts as Claude's: a long Master Direction can take minutes to read.
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofMinutes(10));
        return new OpenAiStyleSimplifier(p, props.getMaxOutputTokens(), RestClient.builder().requestFactory(factory));
    }

    /** The first setting a provider lacks, by its name in deploy/.env. */
    private static String missing(AiProperties.Provider p) {
        String pre = prefix(p);
        return p.apiKey().isEmpty() ? pre + "_API_KEY" : p.baseUrl().isEmpty() ? pre + "_BASE_URL" : pre + "_MODEL";
    }

    private static String prefix(AiProperties.Provider p) {
        return p.name().equals("custom") ? "CUSTOM_AI" : p.name().toUpperCase(Locale.ROOT);
    }
}
