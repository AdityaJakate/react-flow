package com.eqomply.rbisimplify.common;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class RbiDatesTest {
    @Test
    void readsTheFormatsInTheData() {
        assertEquals(LocalDate.of(2027, 1, 1), RbiDates.exactDate("1 Jan 2027").orElseThrow());
        assertEquals(LocalDate.of(2027, 4, 1), RbiDates.exactDate("April 1, 2027").orElseThrow());
        assertEquals(LocalDate.of(2026, 10, 1), RbiDates.exactDate("October 01, 2026").orElseThrow());
        assertEquals(LocalDate.of(2026, 7, 1), RbiDates.exactDate("2026-07-01").orElseThrow());
        assertEquals(LocalDate.of(2025, 11, 28), RbiDates.exactDate("28 Nov 2025").orElseThrow());
    }

    @Test
    void wordsAroundADateAreNotAnEffectiveDate() {
        LocalDate issued = LocalDate.of(2025, 11, 28);
        assertEquals(issued, RbiDates.effectiveOn("Master Direction", "Repealed 28 Nov 2025", issued));
        assertEquals(issued, RbiDates.effectiveOn("Circular", null, issued));
        assertNull(RbiDates.effectiveOn("Draft", "Not binding", issued));
        assertEquals(LocalDate.of(2027, 1, 1), RbiDates.effectiveOn("Amendment", "1 Jan 2027", issued));
    }

    @Test
    void findsADateInsideASentence() {
        assertEquals(LocalDate.of(2027, 4, 1), RbiDates.firstDate("These Directions shall come into effect from April 1, 2027.").orElseThrow());
        assertTrue(RbiDates.firstDate("Monthly, by the 5th").isEmpty());
        assertTrue(RbiDates.firstDate("February 30, 2026").isEmpty(), "not a real day");
    }

    @Test
    void readsUpdatedAsOnFromEitherField() {
        assertEquals(LocalDate.of(2026, 10, 1), RbiDates.updatedAsOn("Updated as on October 01, 2026", null));
        assertEquals(LocalDate.of(2026, 7, 1), RbiDates.updatedAsOn(null, "In force · Updated as on 1 Jul 2026"));
        assertNull(RbiDates.updatedAsOn(null, "Listed by RBI"));
    }
}
