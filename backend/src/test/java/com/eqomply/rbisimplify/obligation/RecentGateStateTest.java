package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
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

    /** A background that runs nothing until the test says so. */
    static class HeldBackground implements Executor {
        final List<Runnable> waiting = new ArrayList<>();
        @Override public void execute(Runnable task) { waiting.add(task); }
        void runAll() { List<Runnable> now = new ArrayList<>(waiting); waiting.clear(); now.forEach(Runnable::run); }
    }

    private static TrustGate countingGate(AtomicInteger asked) {
        TrustGate gate = mock(TrustGate.class);
        when(gate.state()).thenAnswer(i -> new GateState(asked.incrementAndGet() > 1, List.of(), "line " + asked.get()));
        return gate;
    }

    @Test
    void theFirstAskWaitsThenAReadingIsReusedForTenMinutesAndRefreshedInTheBackground() {
        AtomicInteger asked = new AtomicInteger();
        TrustGate gate = countingGate(asked);
        MovableClock clock = new MovableClock();
        HeldBackground background = new HeldBackground();
        RecentGateState recent = new RecentGateState(gate, clock, background, false);

        assertEquals("line 1", recent.get().line(), "no reading yet: worked out now");
        clock.now = clock.now.plusSeconds(9 * 60);
        assertEquals("line 1", recent.get().line());
        assertTrue(background.waiting.isEmpty());

        clock.now = clock.now.plusSeconds(60);
        assertEquals("line 1", recent.get().line(), "old reading returned at once");
        assertEquals("line 1", recent.get().line());
        assertEquals(1, background.waiting.size(), "one background reading, however many ask");
        background.runAll();
        assertEquals("line 2", recent.get().line());
        verify(gate, times(2)).state();
    }

    @Test
    void theAppStartWorksItOutInTheBackgroundAndAFailureKeepsTheLastReading() {
        AtomicInteger asked = new AtomicInteger();
        TrustGate gate = countingGate(asked);
        MovableClock clock = new MovableClock();
        HeldBackground background = new HeldBackground();
        RecentGateState recent = new RecentGateState(gate, clock, background, true);
        recent.warmUp();
        background.runAll();
        assertEquals("line 1", recent.get().line());
        verify(gate, times(1)).state();

        when(gate.state()).thenThrow(new IllegalStateException("database away"));
        clock.now = clock.now.plus(RecentGateState.MAX_AGE);
        recent.get();
        background.runAll();
        assertEquals("line 1", recent.get().line(), "a failed refresh keeps the last reading");
        assertEquals(1, background.waiting.size(), "and the next ask tries again");
    }

    @Test
    void noWarmUpWhenSwitchedOff() {
        HeldBackground background = new HeldBackground();
        new RecentGateState(mock(TrustGate.class), new MovableClock(), background, false).warmUp();
        assertTrue(background.waiting.isEmpty());
    }
}
