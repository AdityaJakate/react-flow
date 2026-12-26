package com.eqomply.rbisimplify.ai;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonSchemaLocalValidation;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.models.beta.messages.StructuredMessage;
import com.anthropic.models.beta.messages.StructuredMessageCreateParams;

import java.time.Duration;

/**
 * Calls Claude through the Anthropic Java SDK with structured output, so the answer always fits {@link AiResult}.
 * If a safety check declines a request, the API's default fallback model answers instead.
 * {@link AiConfig} creates it when Claude is the provider in use.
 */
public class ClaudeSimplifier implements Simplifier {
    private final AiProperties props;
    private volatile AnthropicClient client;

    public ClaudeSimplifier(AiProperties props) { this.props = props; }

    @Override
    public boolean available() { return !props.getApiKey().isBlank(); }

    @Override
    public String provider() { return "claude"; }

    @Override
    public String model() { return props.getModel(); }

    private AnthropicClient client() {
        if (client == null) {
            synchronized (this) {
                if (client == null) {
                    AnthropicOkHttpClient.Builder b = AnthropicOkHttpClient.builder()
                            .apiKey(props.getApiKey()).timeout(Duration.ofMinutes(10)).maxRetries(3);
                    if (!props.getBaseUrl().isBlank()) b.baseUrl(props.getBaseUrl());
                    client = b.build();
                }
            }
        }
        return client;
    }

    /** The request for one document. Building it also checks that {@link AiResult} makes a schema the API accepts. */
    StructuredMessageCreateParams<AiResult> params(String system, String user) {
        return MessageCreateParams.builder()
                .model(props.getModel())
                .maxTokens(props.getMaxOutputTokens())
                .addBeta("server-side-fallback-2026-07-01")
                .fallbacksDefault()
                .outputConfig(AiResult.class, BetaOutputConfig.Effort.of(props.getEffort()), JsonSchemaLocalValidation.YES)
                .system(system)
                .addUserMessage(user)
                .build();
    }

    @Override
    public Answer simplify(String system, String user) {
        StructuredMessage<AiResult> msg = client().beta().messages().create(params(system, user));
        long in = msg.usage().inputTokens(), out = msg.usage().outputTokens();
        BetaStopReason stop = msg.stopReason().orElse(null);
        if (BetaStopReason.REFUSAL.equals(stop)) return new Answer(null, "Declined", props.getModel(), in, out);
        if (BetaStopReason.MAX_TOKENS.equals(stop)) return new Answer(null, "Failed: the answer was longer than the output limit", props.getModel(), in, out);
        AiResult result = msg.content().stream().flatMap(b -> b.text().stream()).map(t -> t.text()).findFirst().orElse(null);
        if (result == null) return new Answer(null, "Failed: no answer came back", props.getModel(), in, out);
        return Answer.done(result, props.getModel(), in, out);
    }
}
