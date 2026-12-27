package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class GateStateTest {
    static TrustGate.Metrics metrics(int notLive, int shownUnverified, List<String> notInText, double undated) {
        return new TrustGate.Metrics(1000, notLive, shownUnverified, 10, 5, 5, notInText, (int) (undated * 10), undated, 5.0,
                undated < 5.0, Map.of(), Optional.empty());
    }

    @Test
    void metWhenEveryCheckPasses() {
        GateState g = GateState.of(metrics(0, 0, List.of(), 4.9));
        assertTrue(g.met());
        assertTrue(g.reasons().isEmpty());
        assertEquals(GateState.MET_LINE, g.line());
    }

    @Test
    void saysWhatIsStillBeingChecked() {
        GateState g = GateState.of(metrics(0, 0, List.of(), 55.7));
        assertFalse(g.met());
        assertEquals("This register is still being checked: 55.7% of duties have no due date yet.", g.line());
        assertEquals(List.of("55.7% of duties have no due date yet (target under 5%)."), g.reasons());

        GateState all = GateState.of(metrics(1, 2, List.of("o1"), 5.0));
        assertEquals("This register is still being checked: 5% of duties have no due date yet; 1 duty of documents that no "
                + "longer apply is still listed; 2 quotes shown are not checked against RBI's text; 1 stored quote cannot be found "
                + "in RBI's text.", all.line());
        assertEquals(4, all.reasons().size());
    }
}
