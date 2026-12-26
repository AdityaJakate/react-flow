package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RecentGateStateTest {
    static class MovableClock extends Clock {
        Instant now = Instant.parse("2026-12-26T06:30:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Test
    void reusesTheGateForTenMinutesThenAsksAgain() {
        TrustGate gate = mock(TrustGate.class);
        AtomicInteger asked = new AtomicInteger();
        when(gate.state()).thenAnswer(i -> new GateState(asked.incrementAndGet() > 1, List.of(), "line " + asked.get()));
        MovableClock clock = new MovableClock();
        RecentGateState recent = new RecentGateState(gate, clock);
        assertEquals("line 1", recent.get().line());
        clock.now = clock.now.plusSeconds(9 * 60);
        assertEquals("line 1", recent.get().line());
        clock.now = clock.now.plusSeconds(60);
        assertEquals("line 2", recent.get().line());
        verify(gate, times(2)).state();
    }
}
