package com.eqomply.rbisimplify.versions;

import com.eqomply.rbisimplify.document.StoredVersion;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** When RBI's page is behind an amendment we applied, it doesn't undo it. TEST DATA. */
class TextRereadRulesTest {
    static final LocalDate JAN = LocalDate.of(2024, 1, 1), JUN = LocalDate.of(2026, 6, 1);

    static StoredVersion v(long id, String body, LocalDate from, LocalDate to, String madeBy) {
        return new StoredVersion(id, 1, 1L, "c2/8", "c2", "Chapter II", 1, "8", null, body, null, 1, null, null, from, to, madeBy, null);
    }

    @Test
    void aPageStillShowingTheOldTextIsBehind() {
        StoredVersion old = v(1, "Train every year.", JAN, JUN, "import");
        StoredVersion amended = v(2, "Train twice a year.", JUN, null, "amendment:nt-1");
        List<StoredVersion> line = List.of(old, amended);
        assertTrue(TextReread.pageBehind(amended, line, "Train  every year.", null), "the text before the amendment");
        assertTrue(TextReread.pageBehind(amended, line, "Something else.", LocalDate.of(2026, 5, 1)), "updated before the amendment took effect");
        assertFalse(TextReread.pageBehind(amended, line, "Train thrice a year.", LocalDate.of(2026, 7, 1)), "RBI changed it again since");
        assertFalse(TextReread.pageBehind(v(3, "Read from RBI.", JAN, null, "import"), List.of(), "Other.", null), "only amendments' text is protected");
    }
}
