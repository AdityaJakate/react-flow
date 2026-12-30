package com.eqomply.rbisimplify.review;

import org.springframework.stereotype.Component;

/** Decides whether a checked line goes to the blind audit. A bean so tests can make every line go. */
public interface AuditDice {
    boolean sampled(String key, int percent);

    /** The real dice: {@link AuditSampler}'s fingerprint of the duty and its verdict. */
    @Component
    class Fingerprint implements AuditDice {
        @Override public boolean sampled(String key, int percent) { return AuditSampler.sampled(key, percent); }
    }
}
