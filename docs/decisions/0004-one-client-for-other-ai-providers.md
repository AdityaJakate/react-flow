# 0004: One client for every AI provider other than Claude

Date: 26 December 2026. Status: accepted.

## Problem

Whoever runs the site should be able to use Claude, ChatGPT, Gemini, DeepSeek, Qwen or another model, by setting that provider's key, with the same prompt and the same checks on what comes back.

## Options considered

1. **Each provider's own Java library.** Five libraries to keep up to date, each with its own way of asking for JSON.
2. **A framework such as Spring AI.** One interface, but a large new dependency that would also replace the Claude code that already works.
3. **One small client.** Every provider here accepts the same OpenAI-style chat request, so one class can talk to all of them.

## Decision and why

One small client, `OpenAiStyleSimplifier`, using Spring's `RestClient`, which the app already has. Adding a provider is five lines in `application.yml`. `AiConfig` picks the provider at startup from the keys that are set: Claude first, then the list in order, unless `AI_PROVIDER` names one. A wrong setting turns the AI step off with a one-line reason on the admin page; it never stops the site from starting.

Claude keeps its own library, because it already works, its structured output guarantees the answer's shape, and it has a fallback model when a safety check declines a request.

Every provider is asked for `json_object`, the one JSON setting they all support. It doesn't fix the field names, so the prompt spells out the shape, and `AiSimplifyService.store` checks every citation as before.

## What it costs

The other providers can return the wrong shape or broken JSON. That document is then marked Failed and tried again on the next run. There is no automatic switch to a second provider when the first fails.

## When to revisit

If one provider often returns the wrong shape, or if a provider we need stops accepting OpenAI-style requests.
