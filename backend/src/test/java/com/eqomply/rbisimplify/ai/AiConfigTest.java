package com.eqomply.rbisimplify.ai;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AiConfigTest {
    /** Defaults from application.yml, as Spring would bind them with no keys set. */
    private static final Map<String, String[]> TABLE = new java.util.LinkedHashMap<>();
    static {
        TABLE.put("openai", new String[]{"https://api.openai.com/v1", "gpt-6.3-astra", "max_completion_tokens"});
        TABLE.put("gemini", new String[]{"https://generativelanguage.googleapis.com/v1beta/openai", "gemini-3.8-flash", "max_tokens"});
        TABLE.put("deepseek", new String[]{"https://api.deepseek.com", "deepseek-flash", "max_tokens"});
        TABLE.put("qwen", new String[]{"https://dashscope-intl.aliyuncs.com/compatible-mode/v1", "qwen3.8-max", "max_tokens"});
        TABLE.put("custom", new String[]{"", "", "max_tokens"});
    }

    /** Settings with a key for each named provider, and the defaults for the rest. */
    private static AiProperties props(String... withKeys) {
        Set<String> keyed = Set.of(withKeys);
        AiProperties p = new AiProperties();
        if (keyed.contains("claude")) p.setApiKey("claude-key");
        List<AiProperties.Provider> list = new ArrayList<>();
        TABLE.forEach((name, v) -> list.add(new AiProperties.Provider(name, keyed.contains(name) ? name + "-key" : "", v[0], v[1], v[2])));
        p.setProviders(list);
        return p;
    }

    private static Simplifier pick(AiProperties p) { return AiConfig.pick(p); }

    @Test void usesTheOnlyKeySet() { assertEquals("gemini", pick(props("gemini")).provider()); }

    @Test void claudeComesFirst() {
        Simplifier s = pick(props("openai", "claude"));
        assertEquals("claude", s.provider());
        assertInstanceOf(ClaudeSimplifier.class, s);
    }

    @Test void followsTheOrder() { assertEquals("openai", pick(props("qwen", "openai", "deepseek")).provider()); }

    @Test void theOwnerCanChoose() {
        AiProperties p = props("claude", "qwen");
        p.setProvider(" Qwen ");
        Simplifier s = pick(p);
        assertEquals("qwen", s.provider());
        assertTrue(s.available());
    }

    @Test void aClaudeModelNameNeverGoesToOpenAi() {
        AiProperties p = props("openai");
        p.setModel("claude-opus-5-5");
        assertEquals("gpt-6.3-astra", pick(p).model());
    }

    @Test void chosenProviderWithoutAKeyIsOff() {
        AiProperties p = props("claude");
        p.setProvider("gemini");
        Simplifier s = pick(p);
        assertFalse(s.available());
        assertEquals("gemini", s.provider());
        assertEquals("AI_PROVIDER is gemini, but GEMINI_API_KEY is empty.", s.problem());
    }

    @Test void chosenClaudeWithoutAKeyIsOff() {
        AiProperties p = props("openai");
        p.setProvider("claude");
        assertEquals("AI_PROVIDER is claude, but ANTHROPIC_API_KEY is empty.", pick(p).problem());
    }

    @Test void unknownProviderIsOff() {
        AiProperties p = props("claude");
        p.setProvider("chatgtp");
        Simplifier s = pick(p);
        assertFalse(s.available());
        assertEquals("AI_PROVIDER is chatgtp, which isn't a known provider.", s.problem());
    }

    @Test void noKeysMeansOff() {
        Simplifier s = pick(props());
        assertFalse(s.available());
        assertEquals("No API key is set.", s.problem());
    }

    @Test void customNeedsAddressAndModel() {
        Simplifier s = pick(props("custom"));
        assertFalse(s.available());
        assertEquals("CUSTOM_AI_API_KEY is set, but CUSTOM_AI_BASE_URL is empty.", s.problem());
    }

    @Test void aBadAddressIsOffNotACrash() {
        AiProperties p = props();
        p.setProviders(List.of(new AiProperties.Provider("custom", "k", "not a url", "m", null)));
        Simplifier s = pick(p);
        assertFalse(s.available());
        assertEquals("CUSTOM_AI_BASE_URL isn't a valid address.", s.problem());
    }

    @Test void problemsNeverContainAKey() {
        AiProperties p = props("claude", "qwen");
        p.setProvider("gemini");
        assertFalse(pick(p).problem().contains("-key"));
    }

    /** The real application.yml, bound the way Spring binds it at startup, with no keys in the environment. */
    @Test void applicationYmlListsEveryProviderInOrder() throws Exception {
        var sources = new org.springframework.boot.env.YamlPropertySourceLoader()
                .load("application.yml", new org.springframework.core.io.ClassPathResource("application.yml"));
        var env = new org.springframework.core.env.StandardEnvironment();
        // Leave out this machine's own variables, so a key set here can't change the result.
        env.getPropertySources().remove("systemEnvironment");
        env.getPropertySources().remove("systemProperties");
        sources.forEach(env.getPropertySources()::addLast);
        AiProperties p = org.springframework.boot.context.properties.bind.Binder.get(env)
                .bind("app.ai", AiProperties.class).get();
        assertEquals(List.of("openai", "gemini", "deepseek", "qwen", "custom"), p.getProviders().stream().map(AiProperties.Provider::name).toList());
        AiProperties.Provider openai = p.getProviders().get(0);
        assertEquals("https://api.openai.com/v1", openai.baseUrl());
        assertEquals("max_completion_tokens", openai.outputLimitField());
        assertFalse(openai.ready(), "no key in the environment");
        assertEquals("No API key is set.", pick(p).problem());
    }
}
