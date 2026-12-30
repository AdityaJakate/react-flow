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
             "obligations": [{"title": "...", "plain": "...", "paragraphs": ["12"], "due": "...", "dutyType": "return", "functions": ["cco"],
                              "quote": "...", "bearer": "entity"}],
             "penalties": [{"text": "...", "paragraphs": ["12"]}]}
            summary: 3 to 6 short sentences in plain English. whatChanged: what an amendment, notification or circular changes, or "".
            obligations: at most 25, most important first; title of at most 12 words; due as the text states it, or "";
            dutyType is exactly one of policy, return, disclosure, board_approval, prohibition, records, process (anything else);
            functions lists who carries the duty out, any of board, acb, rmc, alco, itsc_ciso, cco, principal_officer,
            nodal_officer, internal_audit, credit, ops, or [] when the text names none.
            quote: the one sentence of the first cited paragraph that sets the duty, word for word, or "".
            bearer: who the sentence makes do it, exactly one of entity, rbi, customer, auditor, other_body; entity unless
            the sentence plainly names someone else.
            Use [] when there are none.""";

    /** The shape of a due and duty type pass answer ({@link DutyPassResult}). */
    static final String DUTY_PASS_SHAPE = """
            Reply with one JSON object and nothing else, in exactly this shape:
            {"duties": [{"code": "...", "dueWording": "...", "dutyType": "return", "functions": ["cco"]}]}
            One entry per duty you were given, with its code exactly as given.
            dueWording: the words in the cited paragraphs that say when the duty is due or how often, copied exactly, or "";
            dutyType is exactly one of policy, return, disclosure, board_approval, prohibition, records, process (anything else);
            functions lists who carries the duty out, any of board, acb, rmc, alco, itsc_ciso, cco, principal_officer,
            nodal_officer, internal_audit, credit, ops, or [] when the text names none.""";

    /** The shape of an AI checker answer ({@link DutyCheckResult}). */
    static final String CHECK_SHAPE = """
            Reply with one JSON object and nothing else, in exactly this shape:
            {"verdict": "supports", "reason": "..."}
            verdict is exactly one of supports, partly, does_not_support; reason is one short plain sentence.""";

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

    private record Http(int status, String body) {}

    @Override
    public Answer simplify(String system, String user) { return Answer.of(ask(system, user, SHAPE, AiResult.class)); }

    @Override
    public Reply<DutyPassResult> fillDuties(String system, String user) { return ask(system, user, DUTY_PASS_SHAPE, DutyPassResult.class); }

    @Override
    public Reply<DutyCheckResult> checkDuty(String system, String user) { return ask(system, user, CHECK_SHAPE, DutyCheckResult.class); }

    /** One chat request whose answer is read as {@code type}, with {@code shape} spelling that type out for the model. */
    private <T> Reply<T> ask(String system, String user, String shape, Class<T> type) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", provider.model());
        body.put("messages", List.of(
                Map.of("role", "system", "content", system + "\n\n" + shape),
                Map.of("role", "user", "content", user)));
        body.put("response_format", Map.of("type", "json_object"));
        body.put(provider.outputLimitField(), maxOutputTokens);

        Http reply = null;
        for (int attempt = 0; attempt <= waits.size(); attempt++) {
            if (attempt > 0) sleep(waits.get(attempt - 1));
            reply = http.post().uri("/chat/completions").contentType(MediaType.APPLICATION_JSON).body(body)
                    .exchange((req, res) -> new Http(res.getStatusCode().value(),
                            new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8)));
            if (reply.status() != 429 && reply.status() < 500) break;
        }
        // Never pass the provider's error body on: some repeat the key that was sent.
        if (reply.status() == 401 || reply.status() == 403) return failed(provider.name() + " rejected the API key", 0, 0);
        if (reply.status() >= 300) return failed(provider.name() + " answered with error " + reply.status(), 0, 0);
        return read(reply.body(), type);
    }

    private <T> Reply<T> read(String body, Class<T> type) {
        JsonNode root;
        try { root = JSON.readTree(body); } catch (Exception e) { return failed("the answer was not valid JSON", 0, 0); }
        long in = root.path("usage").path("prompt_tokens").asLong(), out = root.path("usage").path("completion_tokens").asLong();
        JsonNode choice = root.path("choices").path(0);
        String finish = choice.path("finish_reason").asText("");
        JsonNode message = choice.path("message");
        if (!message.path("refusal").asText("").isBlank() || finish.equals("content_filter"))
            return Reply.declined(provider.model(), in, out);
        if (finish.equals("length")) return failed("the answer was longer than the output limit", in, out);
        String content = message.path("content").asText("").strip();
        if (content.isEmpty()) return failed("no answer came back", in, out);
        // Some models wrap the object in a Markdown code fence even when asked for JSON only.
        content = content.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
        try {
            T result = JSON.readValue(content, type);
            return result == null ? failed("no answer came back", in, out) : Reply.done(result, provider.model(), in, out);
        } catch (Exception e) {
            return failed("the answer was not valid JSON", in, out);
        }
    }

    private <T> Reply<T> failed(String why, long in, long out) { return Reply.failed(why, provider.model(), in, out); }

    private static void sleep(Duration d) {
        try { Thread.sleep(d); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
