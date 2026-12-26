package com.eqomply.rbisimplify.obligation;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * The trust gate as of the last few minutes, for lines that only describe it (export footers). Working the gate out
 * re-reads every stored quote against RBI's text, which takes seconds on the full register, so a public download
 * reuses an answer up to {@link #MAX_AGE} old. Anything that acts on the gate (the weekly email) asks
 * {@link TrustGate#state()} itself.
 */
@Component
public class RecentGateState {
    static final Duration MAX_AGE = Duration.ofMinutes(10);

    private final TrustGate gate;
    private final Clock clock;
    private volatile Instant readAt;
    private volatile GateState state;

    public RecentGateState(TrustGate gate, Clock clock) {
        this.gate = gate; this.clock = clock;
    }

    public GateState get() {
        Instant now = clock.instant();
        GateState s = state;
        if (s != null && readAt != null && readAt.plus(MAX_AGE).isAfter(now)) return s;
        synchronized (this) {
            if (state == null || readAt == null || !readAt.plus(MAX_AGE).isAfter(now)) {
                state = gate.state();
                readAt = now;
            }
            return state;
        }
    }
}
