package com.eqomply.rbisimplify.obligation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The trust gate as of the last few minutes, for lines that only describe it (export footers, the weekly email card,
 * the admin status). Working the gate out re-reads every stored quote against RBI's text, which takes seconds on the
 * full register, so requests don't wait for it: it is worked out in the background when the app starts, and a reading
 * older than {@link #MAX_AGE} is still returned while a fresh one is worked out in the background. Only a request
 * that comes before the first reading is done waits for it. Anything that acts on the gate (the weekly email) asks
 * {@link TrustGate#state()} itself.
 */
@Component
public class RecentGateState {
    private static final Logger log = LoggerFactory.getLogger(RecentGateState.class);
    static final Duration MAX_AGE = Duration.ofMinutes(10);

    private record Reading(GateState state, Instant at) {}

    private final TrustGate gate;
    private final Clock clock;
    private final Executor background;
    private final boolean warmOnStart;
    private final AtomicReference<Reading> last = new AtomicReference<>();
    private final AtomicBoolean refreshing = new AtomicBoolean();
    private final Object reading = new Object();

    @Autowired
    public RecentGateState(TrustGate gate, Clock clock, @Value("${app.gate.warm-on-start:true}") boolean warmOnStart) {
        this(gate, clock, task -> Thread.ofVirtual().name("trust-gate").start(task), warmOnStart);
    }

    RecentGateState(TrustGate gate, Clock clock, Executor background, boolean warmOnStart) {
        this.gate = gate; this.clock = clock; this.background = background; this.warmOnStart = warmOnStart;
    }

    /** Works the gate out once the app is up, so the first download or Overview visit doesn't wait for it. */
    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        if (warmOnStart) refreshInBackground();
    }

    public GateState get() {
        Reading r = last.get();
        if (r == null) return firstReading();
        if (!r.at().plus(MAX_AGE).isAfter(clock.instant())) refreshInBackground();
        return r.state();
    }

    /** Before any reading: work it out now, once, however many requests ask at the same time. */
    private GateState firstReading() {
        synchronized (reading) {
            Reading r = last.get();
            return r != null ? r.state() : read();
        }
    }

    /** At most one background reading at a time; a failure keeps the last reading. */
    private void refreshInBackground() {
        if (!refreshing.compareAndSet(false, true)) return;
        try {
            background.execute(() -> {
                try {
                    synchronized (reading) { read(); }
                } catch (RuntimeException e) {
                    log.warn("Trust gate not worked out: {}", e.toString());
                } finally {
                    refreshing.set(false);
                }
            });
        } catch (RuntimeException e) {
            refreshing.set(false);
            throw e;
        }
    }

    private GateState read() {
        GateState s = gate.state();
        last.set(new Reading(s, clock.instant()));
        return s;
    }
}
