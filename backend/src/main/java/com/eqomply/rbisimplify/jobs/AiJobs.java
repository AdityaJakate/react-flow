package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.ai.Simplifier;

import java.util.Objects;
import java.util.Optional;

/** What every job that calls the AI provider shares. */
final class AiJobs {
    private AiJobs() {}

    static final String NO_KEY = "No API key is set.";

    /** Why the AI can't be called on this server, or empty when it can. */
    static Optional<String> unavailableReason(Simplifier simplifier) {
        return simplifier.available() ? Optional.empty() : Optional.of(Objects.requireNonNullElse(simplifier.problem(), NO_KEY));
    }
}
