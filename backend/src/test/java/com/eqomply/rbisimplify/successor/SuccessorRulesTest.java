package com.eqomply.rbisimplify.successor;

import com.eqomply.rbisimplify.successor.SuccessorRules.*;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** TEST DATA: duty titles and sentences written for these tests. */
class SuccessorRulesTest {
    static final Duty REPORT = new Duty("mc-1", "Report frauds to RBI within 14 days", "An NBFC shall report every fraud to the Reserve Bank within 14 days.");
    static final Duty TRAIN = new Duty("mc-2", "Train staff on fraud risks every year", null);
    static final Duty POLICY = new Duty("mc-3", "Have a Board-approved fraud policy", "An NBFC shall have a Board-approved fraud policy.");

    @Test
    void sameSentenceIsCarriedInto() {
        List<Decision> d = SuccessorRules.decide(List.of(REPORT), List.of(
                new Duty("md-7", "Report each fraud within 14 days", "An NBFC shall report every fraud to the Reserve Bank within 14 days."),
                new Duty("md-8", "Report frauds to RBI within 14 days", "An NBFC shall report every fraud to the Reserve Bank within 21 days.")),
                Kind.UNKNOWN);
        assertEquals(Kind.CARRIED_INTO, d.get(0).kind());
        assertEquals("md-7", d.get(0).successorCode());
        assertEquals(1.0, d.get(0).score());
        assertEquals("Same words as md-7.", d.get(0).note());
    }

    @Test
    void closeWordsAreChangedIn() {
        List<Decision> d = SuccessorRules.decide(List.of(REPORT), List.of(
                new Duty("md-8", "Report frauds to RBI within 21 days", "An NBFC shall report every fraud to the Reserve Bank within 21 days.")),
                Kind.UNKNOWN);
        assertEquals(Kind.CHANGED_IN, d.get(0).kind());
        assertEquals("md-8", d.get(0).successorCode());
        assertTrue(d.get(0).score() >= 0.6 && d.get(0).score() < 1.0);
    }

    @Test
    void noMatchIsWhatTheCallerSays() {
        List<Decision> unknown = SuccessorRules.decide(List.of(TRAIN), List.of(new Duty("md-9", "Publish annual accounts", null)), Kind.UNKNOWN);
        assertEquals(Kind.UNKNOWN, unknown.get(0).kind());
        assertNull(unknown.get(0).successorCode());
        List<Decision> dropped = SuccessorRules.decide(List.of(TRAIN), List.of(), Kind.DROPPED_BY_RBI);
        assertEquals(Kind.DROPPED_BY_RBI, dropped.get(0).kind());
        assertEquals("No live duty of a successor document.", dropped.get(0).note());
    }

    @Test
    void eachSuccessorIsUsedOnceBestFirst() {
        Duty same = new Duty("md-1", "Have a Board-approved fraud policy", "An NBFC shall have a Board-approved fraud policy.");
        List<Decision> d = SuccessorRules.decide(List.of(POLICY, new Duty("mc-4", "Have a Board approved fraud policy", null)),
                List.of(same), Kind.UNKNOWN);
        assertEquals(Kind.CARRIED_INTO, d.get(0).kind());
        assertEquals(Kind.UNKNOWN, d.get(1).kind(), "md-1 went to the identical one");
    }

    @Test
    void titlesWithoutSentences() {
        assertEquals(Kind.CARRIED_INTO, SuccessorRules.decide(List.of(TRAIN), List.of(new Duty("md-2", "Train staff on fraud risks every year!", null)),
                Kind.UNKNOWN).get(0).kind());
        assertEquals(Kind.CHANGED_IN, SuccessorRules.decide(List.of(TRAIN), List.of(new Duty("md-2", "Train staff on fraud risks twice a year", null)),
                Kind.UNKNOWN).get(0).kind());
    }

    @Test
    void candidatesBestFirst() {
        List<Candidate> c = SuccessorRules.candidates(REPORT, List.of(new Duty("a", "Publish accounts", null),
                new Duty("b", "Report frauds within 14 days", null), new Duty("c", "Report frauds to RBI within 14 days", null)), 2);
        assertEquals(List.of("c", "b"), c.stream().map(Candidate::code).toList());
    }

    @Test
    void lines() {
        assertEquals("Carried into FRM-021", SuccessorRules.line(Kind.CARRIED_INTO, "FRM-021", null));
        assertEquals("Changed in FRM-021", SuccessorRules.line(Kind.CHANGED_IN, "FRM-021", null));
        assertEquals("Dropped by RBI on 1 Jun 2026", SuccessorRules.line(Kind.DROPPED_BY_RBI, null, LocalDate.of(2026, 6, 1)));
        assertEquals("Dropped by RBI", SuccessorRules.line(Kind.DROPPED_BY_RBI, null, null));
        assertEquals("Where it went isn't known yet", SuccessorRules.line(Kind.UNKNOWN, null, null));
        assertThrows(IllegalArgumentException.class, () -> Kind.of("moved"));
    }
}
