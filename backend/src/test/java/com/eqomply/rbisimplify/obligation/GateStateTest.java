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

    @Test
    void ambiguousCitationsHiddenQuotesCapHitsAndIncompleteDocumentsKeepTheGateShut() {
        TrustGate.Metrics base = metrics(0, 0, List.of(), 1.0);
        TrustGate.Metrics m = new TrustGate.Metrics(base.liveObligations(), 0, 0, 10, 5, 5, List.of(), 10, 1.0, 5.0, true, Map.of(),
                Optional.empty(), 2, 1, 0, List.of(), 40);
        GateState g = GateState.of(m);
        assertFalse(g.met());
        assertEquals(List.of("2 AI duties cite a paragraph number used in more than one chapter.",
                "1 AI quote is hidden until the re-anchor job places it."), g.reasons());
        assertEquals("This register is still being checked: 2 AI duties cite a paragraph number used in more than one chapter; "
                + "1 AI quote is hidden until the re-anchor job places it.", g.line());

        TrustGate.Metrics capOnly = new TrustGate.Metrics(1000, 0, 0, 10, 5, 5, List.of(), 10, 1.0, 5.0, true, Map.of(),
                Optional.empty(), 0, 0, 3, List.of("md-1"), 0);
        GateState cap = GateState.of(capOnly);
        assertFalse(cap.met(), "phase 2: a chapter at the 25-duty limit keeps the gate shut");
        assertEquals(List.of("3 documents' AI reading hit the limit of 25 duties in a chapter, so they may have more."), cap.reasons());

        TrustGate.Metrics incomplete = new TrustGate.Metrics(1000, 0, 0, 10, 5, 5, List.of(), 10, 1.0, 5.0, true, Map.of(),
                Optional.empty(), 0, 0, 0, List.of(), 0, 1, List.of("md-9"), 4);
        GateState inc = GateState.of(incomplete);
        assertFalse(inc.met());
        assertEquals(List.of("1 document has duty sentences with no duty or reason yet (4 sentences)."), inc.reasons());
        assertTrue(GateState.of(new TrustGate.Metrics(1000, 0, 0, 10, 5, 5, List.of(), 10, 1.0, 5.0, true, Map.of(),
                Optional.empty(), 0, 0, 0, List.of(), 0, 0, List.of(), 0)).met());
    }
}
