package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.document.DocumentStatusCalculator.ChangeLink;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static com.eqomply.rbisimplify.document.DocumentStatus.*;
import static org.junit.jupiter.api.Assertions.*;

class DocumentStatusCalculatorTest {
    static final LocalDate TODAY = LocalDate.of(2026, 12, 26);

    static DocumentFacts facts(String type, LocalDate effective) {
        return new DocumentFacts(type, effective, null, null, false, null);
    }

    static ComputedStatus status(DocumentFacts f) { return DocumentStatusCalculator.compute(f, TODAY); }

    @Test
    void anEndThatHasHappenedWins() {
        var f = new DocumentFacts("Master Circular", LocalDate.of(2023, 4, 1), EndKind.SUPERSEDED, LocalDate.of(2024, 4, 1), true, null);
        assertEquals(SUPERSEDED, status(f).kind());
        assertFalse(status(f).live());
    }

    @Test
    void anEndWithNoDateHasHappened() {
        var f = new DocumentFacts("Master Circular", LocalDate.of(2023, 4, 1), EndKind.WITHDRAWN, null, false, null);
        assertEquals(WITHDRAWN, status(f).kind());
        assertEquals("Withdrawn", status(f).label());
    }

    @Test
    void aRepealFromNextYearLeavesItInForceToday() {
        var f = new DocumentFacts("Master Direction", LocalDate.of(2025, 11, 28), EndKind.REPEALED, LocalDate.of(2027, 4, 1), false, null);
        assertEquals(IN_FORCE, status(f).kind());
        assertEquals(REPEALED, DocumentStatusCalculator.compute(f, LocalDate.of(2027, 4, 1)).kind(), "repealed on the day itself");
    }

    @Test
    void draftsAreNeverLive() {
        assertEquals(DRAFT, status(facts("Draft", null)).kind());
        assertFalse(DRAFT.live());
    }

    @Test
    void aFutureStartCarriesItsDate() {
        ComputedStatus s = status(facts("Amendment", LocalDate.of(2027, 1, 1)));
        assertEquals(IN_FORCE_FROM, s.kind());
        assertEquals("In force from 1 Jan 2027", s.label());
        assertTrue(s.live());
    }

    @Test
    void futureParagraphsMakeItPartlyInForce() {
        assertEquals(PARTLY_IN_FORCE, status(new DocumentFacts("Master Direction", LocalDate.of(2025, 11, 28), null, null, true, null)).kind());
    }

    @Test
    void anInForceAmendmentMarksItAmended() {
        ComputedStatus s = status(new DocumentFacts("Master Direction", LocalDate.of(2025, 11, 28), null, null, false, LocalDate.of(2026, 6, 24)));
        assertEquals(AMENDED, s.kind());
        assertEquals("In force, amended 24 Jun 2026", s.label());
    }

    @Test
    void inForceFromItsDateAndIssuedWithout() {
        assertEquals(IN_FORCE, status(facts("Circular", TODAY)).kind());
        assertEquals(ISSUED, status(facts("Circular", null)).kind());
    }

    @Test
    void onlyInForceAmendmentsCount() {
        Map<Long, DocumentFacts> all = Map.of(
                1L, facts("Master Direction", LocalDate.of(2025, 11, 28)),
                2L, facts("Amendment", LocalDate.of(2026, 6, 24)),
                3L, facts("Amendment", LocalDate.of(2027, 1, 1)),
                4L, facts("Master Direction", LocalDate.of(2025, 11, 28)),
                5L, facts("Notification", LocalDate.of(2026, 1, 1)));
        var links = List.of(new ChangeLink(2, 1), new ChangeLink(3, 1), new ChangeLink(3, 4), new ChangeLink(5, 4));
        Map<Long, ComputedStatus> s = DocumentStatusCalculator.computeAll(all, links, TODAY);
        assertEquals(AMENDED, s.get(1L).kind());
        assertEquals(LocalDate.of(2026, 6, 24), s.get(1L).on(), "the later amendment is not in force yet");
        assertEquals(IN_FORCE, s.get(4L).kind(), "a future amendment and a notification don't count");
        assertEquals(IN_FORCE_FROM, s.get(3L).kind());
    }

    @Test
    void liveKindsAreTheOnesTheRegisterCounts() {
        for (DocumentStatus k : List.of(IN_FORCE_FROM, IN_FORCE, PARTLY_IN_FORCE, AMENDED, ISSUED)) assertTrue(k.live(), k.name());
        for (DocumentStatus k : List.of(DRAFT, SUPERSEDED, REPEALED, WITHDRAWN)) assertFalse(k.live(), k.name());
    }
}
