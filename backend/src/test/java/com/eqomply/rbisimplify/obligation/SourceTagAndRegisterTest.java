package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SourceTagAndRegisterTest {
    static Obligation obligation(String source) {
        Obligation o = new Obligation();
        o.source = source;
        return o;
    }

    @Test
    void mappingThenReviewedThenAi() {
        Obligation o = obligation(Obligation.SOURCE_AI);
        assertEquals(SourceTag.Kind.AI_UNCHECKED, SourceTag.of(o).kind());
        o.markReviewed(true, "editor1", Instant.parse("2026-12-26T06:00:00Z"));
        SourceTag reviewed = SourceTag.of(o);
        assertEquals(SourceTag.Kind.REVIEWED, reviewed.kind());
        assertEquals("editor1", reviewed.reviewedBy());
        o.mapping = true;
        assertEquals(SourceTag.Kind.OUR_MAPPING, SourceTag.of(o).kind());
        assertEquals(SourceTag.Kind.RBI_TEXT, SourceTag.of(obligation(Obligation.SOURCE_EDITOR)).kind());
    }

    @Test
    void takingAReviewBackClearsWhoAndWhen() {
        Obligation o = obligation(Obligation.SOURCE_AI);
        o.markReviewed(true, "editor1", Instant.now());
        o.markReviewed(false, "editor1", Instant.now());
        assertEquals(ReviewState.UNCHECKED, o.reviewState);
        assertNull(o.reviewedBy);
        assertNull(o.reviewedAt);
    }

    @Test
    void theRegisterCountsLiveDutiesOnly() {
        Obligation o = obligation(Obligation.SOURCE_AI);
        o.dueKind = DueKind.RECURRING;
        assertTrue(Register.counts(o, true));
        assertFalse(Register.counts(o, false), "its document no longer applies");
        o.dueKind = DueKind.TAKES_EFFECT;
        assertFalse(Register.counts(o, true));
        assertTrue(Register.takesEffectEvent(o, true));
        o.dueKind = DueKind.ONGOING;
        o.retiredAt = Instant.now();
        assertFalse(Register.counts(o, true), "a retired duty is not counted");
    }

    @Test
    void onlyChangedFieldsAreListed() {
        ObligationText a = new ObligationText("Title", "Plain", "Quote", "12", "Quarterly");
        Map<String, ObligationText.FieldChange> d = a.changesTo(new ObligationText("Title", "Plain, better", "Quote", "12", "Monthly"));
        assertEquals(java.util.List.of("plain", "due"), java.util.List.copyOf(d.keySet()));
        assertEquals("Quarterly", d.get("due").old());
        assertTrue(a.changesTo(a).isEmpty());
    }
}
