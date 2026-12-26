package com.eqomply.rbisimplify.ai;

/** Sends one document to a language model and returns its reading. Kept as an interface so tests can stand in for it. */
public interface Simplifier {
    record Answer(AiResult result, String outcome, String model, long inputTokens, long outputTokens) {
        static Answer done(AiResult r, String model, long in, long out) { return new Answer(r, "Done", model, in, out); }
    }

    /** True when a model can be called, for example when an API key is set. */
    boolean available();

    /** claude, openai, gemini, deepseek, qwen or custom. */
    String provider();

    String model();

    /** Why {@link #available()} is false, in one sentence, or null when there is nothing to say. */
    default String problem() { return null; }

    Answer simplify(String system, String user);
}
