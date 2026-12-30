package com.eqomply.rbisimplify.ai;

/** Sends one document to a language model and returns its reading. Kept as an interface so tests can stand in for it. */
public interface Simplifier {
    /**
     * What the model sent back for one request, whatever its shape. {@code result} is null unless {@code outcome} is
     * "Done"; otherwise the outcome is "Declined" or "Failed: why".
     */
    record Reply<T>(T result, String outcome, String model, long inputTokens, long outputTokens) {
        public static final String DONE = "Done";
        public static final String DECLINED = "Declined";
        static final String FAILED = "Failed: ";

        public static <T> Reply<T> done(T result, String model, long in, long out) { return new Reply<>(result, DONE, model, in, out); }

        public static <T> Reply<T> declined(String model, long in, long out) { return new Reply<>(null, DECLINED, model, in, out); }

        public static <T> Reply<T> failed(String why, String model, long in, long out) {
            return new Reply<>(null, FAILED + why, model, in, out);
        }

        public boolean isFailed() { return outcome.startsWith(FAILED); }
    }

    /** A document's reading: the {@link Reply} of {@link #simplify}, kept as its own type for the callers that store it. */
    record Answer(AiResult result, String outcome, String model, long inputTokens, long outputTokens) {
        static Answer done(AiResult r, String model, long in, long out) { return new Answer(r, Reply.DONE, model, in, out); }

        static Answer of(Reply<AiResult> r) { return new Answer(r.result(), r.outcome(), r.model(), r.inputTokens(), r.outputTokens()); }
    }

    /** True when a model can be called, for example when an API key is set. */
    boolean available();

    /** claude, openai, gemini, deepseek, qwen or custom. */
    String provider();

    String model();

    /** Why {@link #available()} is false, in one sentence, or null when there is nothing to say. */
    default String problem() { return null; }

    Answer simplify(String system, String user);

    /**
     * Asks for the due wording and the duty type and functions of duties the rules could not settle, given their cited
     * paragraphs (see {@link AiDutyPassService}). Providers that can't answer in this shape keep this default.
     */
    default Reply<DutyPassResult> fillDuties(String system, String user) {
        throw new UnsupportedOperationException(provider() + " can't fill in due dates and duty types.");
    }

    /**
     * Asks whether one duty's exact sentence supports it ({@link AiCheckService}). Providers that can't answer in this
     * shape keep this default.
     */
    default Reply<DutyCheckResult> checkDuty(String system, String user) {
        throw new UnsupportedOperationException(provider() + " can't check duties against their sentence.");
    }
}
