package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.document.VersionTimeline.Plan;
import com.eqomply.rbisimplify.document.VersionTimeline.Version;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VersionTimelineTest {
    static final LocalDate JAN = LocalDate.of(2024, 1, 1), JUN = LocalDate.of(2026, 6, 1), SEP = LocalDate.of(2026, 9, 1);

    static Version v(long id, String body, LocalDate from, LocalDate to) {
        return new Version(id, body, from, to, "import", null);
    }

    @Test
    void validOnAndEmpty() {
        Version a = v(1, "A", JAN, JUN);
        assertTrue(a.validOn(JAN));
        assertTrue(a.validOn(JUN.minusDays(1)));
        assertFalse(a.validOn(JUN), "the end day is the next version's");
        assertFalse(a.validOn(JAN.minusDays(1)));
        assertTrue(v(2, "B", JUN, JUN).empty());
        assertThrows(IllegalArgumentException.class, () -> v(3, "C", JUN, JAN));
    }

    @Test
    void aChangeClosesTheCoveringVersionAndOpensANewOne() {
        List<Version> line = List.of(v(1, "A", JAN, null));
        Plan p = VersionTimeline.change(line, JUN, "B", "amendment:nt-1");
        assertTrue(p.writes());
        assertEquals(1L, p.close().id());
        assertEquals(JUN, p.closeOn());
        assertEquals("amendment:nt-1", p.closedBy());
        assertEquals(new Version(null, "B", JUN, null, "amendment:nt-1", null), p.open());
    }

    @Test
    void aChangeBeforeALaterVersionEndsWhereTheOldOneDid() {
        List<Version> line = List.of(v(1, "A", JAN, SEP), v(2, "C", SEP, null));
        Plan p = VersionTimeline.change(line, JUN, "B", "amendment:nt-1");
        assertEquals(1L, p.close().id());
        assertEquals(SEP, p.open().validTo(), "the later version stays where it is");
    }

    @Test
    void theSameWordsWriteNothing() {
        Plan p = VersionTimeline.change(List.of(v(1, "Every NBFC  shall\nreport.", JAN, null)), JUN, "Every NBFC shall report.", "import");
        assertTrue(p.unchanged());
        assertFalse(p.writes());
    }

    @Test
    void aDeleteOnlyCloses() {
        Plan p = VersionTimeline.change(List.of(v(1, "A", JAN, null)), JUN, null, "amendment:nt-2");
        assertEquals(JUN, p.closeOn());
        assertNull(p.open());
        assertTrue(p.writes());
        Plan none = VersionTimeline.change(List.of(v(1, "A", JUN, null)), JAN, null, "amendment:nt-2");
        assertNotNull(none.refused(), "nothing in force that day to delete");
        assertFalse(none.writes());
    }

    @Test
    void anInsertBeforeAnyVersionRunsToTheFirst() {
        Plan p = VersionTimeline.change(List.of(v(1, "A", SEP, null)), JUN, "N", "amendment:nt-3");
        assertNull(p.close());
        assertEquals(SEP, p.open().validTo());
        Plan fresh = VersionTimeline.change(List.of(), JUN, "N", "amendment:nt-3");
        assertNull(fresh.open().validTo());
    }

    @Test
    void onNextAndFirstDay() {
        List<Version> line = List.of(v(1, "A", JAN, JUN), v(9, "X", JUN, JUN), v(2, "B", JUN, SEP));
        assertEquals("A", VersionTimeline.on(line, JAN).body());
        assertEquals("B", VersionTimeline.on(line, JUN).body(), "the empty version is never in force");
        assertNull(VersionTimeline.on(line, SEP), "deleted from September");
        assertEquals("B", VersionTimeline.nextAfter(line, JAN).body());
        assertNull(VersionTimeline.nextAfter(line, JUN));
        assertEquals(JAN, VersionTimeline.firstDay(line));
        assertNull(VersionTimeline.firstDay(List.of()));
    }

    @Test
    void addresses() {
        assertEquals(List.of("c2/5.1", "c2/5.2", "c2/5.1#2", "c2/#p3"), VersionAddress.ofChapter("c2", List.of(
                new VersionAddress.Slot("5.1", 0), new VersionAddress.Slot("5.2", 1), new VersionAddress.Slot("5.1 ", 2),
                new VersionAddress.Slot(" ", 3))));
    }
}
