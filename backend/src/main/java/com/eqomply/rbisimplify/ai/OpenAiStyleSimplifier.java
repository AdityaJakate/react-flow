package com.eqomply.rbisimplify.ai;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Calls any provider with an OpenAI-style chat API: ChatGPT, Gemini, DeepSeek, Qwen, or a model you host yourself.
 * They all take the same request, so one class covers them. Unlike Claude's structured output, json_object does not
 * fix the answer's shape, so the shape is spelled out in the prompt and AiSimplifyService.store checks every citation.
 */
public class OpenAiStyleSimplifier implements Simplifier {
    static final String SHAPE = """
            Reply with one JSON object and nothing else, in exactly this shape:
            {"summary": ["..."], "whatChanged": "...",
             "obligations": [{"title": "...", "plain": "...", "paragraphs": ["12"], "due": "...", "dutyType": "return", "functions": ["cco"]}],
             "penalties": [{"text": "...", "paragraphs": ["12"]}]}
            summary: 3 to 6 short sentences in plain English. whatChanged: what an amendment, notification or circular changes, or "".
            obligations: at most 25, most important first; title of at most 12 words; due as the text states it, or "";
            dutyType is exactly one of policy, return, disclosure, board_approval, prohibition, records, process (anything else);
            functions lists who carries the duty out, any of board, acb, rmc, alco, itsc_ciso, cco, principal_officer,
            nodal_officer, internal_audit, credit, ops, or [] when the text names none.
            Use [] when there are none.""";

    private static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private final AiProperties.Provider provider;
    private final long maxOutputTokens;
    private final RestClient http;
    /** How long to wait before the second and third tries when the provider is busy. Tests set these to zero. */
    List<Duration> waits = List.of(Duration.ofSeconds(2), Duration.ofSeconds(10));

    public OpenAiStyleSimplifier(AiProperties.Provider provider, long maxOutputTokens, RestClient.Builder http) {
        this.provider = provider;
        this.maxOutputTokens = maxOutputTokens;
        this.http = http.baseUrl(provider.baseUrl().replaceAll("/+$", ""))
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + provider.apiKey())
                .build();
    }

    @Override
    public boolean available() { return provider.ready(); }

    @Override
    public String provider() { return provider.name(); }

    @Override
    public String model() { return provider.model(); }

    private record Reply(int status, String body) {}

    @Override
    public Answer simplify(String system, String user) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", provider.model());
        body.put("messages", List.of(
                Map.of("role", "system", "content", system + "\n\n" + SHAPE),
                Map.of("role", "user", "content", user)));
        body.put("response_format", Map.of("type", "json_object"));
        body.put(provider.outputLimitField(), maxOutputTokens);

        Reply reply = null;
        for (int attempt = 0; attempt <= waits.size(); attempt++) {
            if (attempt > 0) sleep(waits.get(attempt - 1));
            reply = http.post().uri("/chat/completions").contentType(MediaType.APPLICATION_JSON).body(body)
                    .exchange((req, res) -> new Reply(res.getStatusCode().value(),
                            new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8)));
            if (reply.status() != 429 && reply.status() < 500) break;
        }
        // Never pass the provider's error body on: some repeat the key that was sent.
        if (reply.status() == 401 || reply.status() == 403) return failed(provider.name() + " rejected the API key", 0, 0);
        if (reply.status() >= 300) return failed(provider.name() + " answered with error " + reply.status(), 0, 0);
        return read(reply.body());
    }

    private Answer read(String body) {
        JsonNode root;
        try { root = JSON.readTree(body); } catch (Exception e) { return failed("the answer was not valid JSON", 0, 0); }
        long in = root.path("usage").path("prompt_tokens").asLong(), out = root.path("usage").path("completion_tokens").asLong();
        JsonNode choice = root.path("choices").path(0);
        String finish = choice.path("finish_reason").asText("");
        JsonNode message = choice.path("message");
        if (!message.path("refusal").asText("").isBlank() || finish.equals("content_filter"))
            return new Answer(null, "Declined", provider.model(), in, out);
        if (finish.equals("length")) return failed("the answer was longer than the output limit", in, out);
        String content = message.path("content").asText("").strip();
        if (content.isEmpty()) return failed("no answer came back", in, out);
        // Some models wrap the object in a Markdown code fence even when asked for JSON only.
        content = content.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
        try {
            AiResult result = JSON.readValue(content, AiResult.class);
            return result == null ? failed("no answer came back", in, out) : Answer.done(result, provider.model(), in, out);
        } catch (Exception e) {
            return failed("the answer was not valid JSON", in, out);
        }
    }

    private Answer failed(String why, long in, long out) { return new Answer(null, "Failed: " + why, provider.model(), in, out); }

    private static void sleep(Duration d) {
        try { Thread.sleep(d); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
