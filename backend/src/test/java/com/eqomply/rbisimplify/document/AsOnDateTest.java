package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.document.Dtos.LinkView;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** A7: reading ?asOn=, whether something had come into force on a day, and the amendments split by that day. */
class AsOnDateTest {
    static final LocalDate MARCH_31 = LocalDate.of(2026, 3, 31);

    @Test
    void readsAnIsoDayAndTreatsBlankAsToday() {
        assertEquals(MARCH_31, AsOnDate.parse("2026-03-31"));
        assertEquals(MARCH_31, AsOnDate.parse(" 2026-03-31 "));
        assertNull(AsOnDate.parse(null));
        assertNull(AsOnDate.parse(" "));
    }

    @Test
    void refusesAnythingElseInPlainWords() {
        for (String bad : List.of("31-03-2026", "2026-02-30", "yesterday", "1899-12-31", "2101-01-01", "2026-3-31")) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> AsOnDate.parse(bad), bad);
            assertEquals("asOn must be a date such as 2026-03-31.", e.getMessage());
        }
    }

    @Test
    void aParagraphStartsOnItsOwnDateElseItsDocumentsAndAnUnknownStartIsNeverInForce() {
        LocalDate doc = LocalDate.of(2025, 11, 28);
        LocalDate later = LocalDate.of(2027, 1, 1);
        assertEquals(later, InForceOn.from(later, doc));
        assertEquals(doc, InForceOn.from(null, doc));
        assertNull(InForceOn.from(null, null));
        assertTrue(InForceOn.on(doc, MARCH_31));
        assertTrue(InForceOn.on(MARCH_31, MARCH_31), "in force on the day itself");
        assertFalse(InForceOn.on(later, MARCH_31));
        assertFalse(InForceOn.on(null, MARCH_31), "a draft has no start");
    }

    @Test
    void aParagraphAnAmendmentInsertedStartsWhenThatAmendmentDoes() {
        LocalDate doc = LocalDate.of(2025, 11, 28);
        LocalDate inserted = LocalDate.of(2027, 1, 1);
        assertEquals(inserted, InForceOn.from(null, doc, inserted));
        assertEquals(doc, InForceOn.from(null, doc, null));
        assertEquals(LocalDate.of(2027, 6, 1), InForceOn.from(LocalDate.of(2027, 6, 1), doc, inserted), "its own later date wins");
        assertEquals(inserted, InForceOn.from(null, null, inserted));
        assertEquals(LocalDate.of(2026, 4, 1), InForceOn.from(LocalDate.of(2026, 4, 1), doc, inserted),
                "its own earlier date wins too: it is the most exact date we hold");
        assertEquals(doc, InForceOn.from(null, doc, LocalDate.of(2025, 1, 1)), "an insert before the document's start moves nothing");

        Dtos.ParagraphNotice insertedBy = new Dtos.ParagraphNotice("a2", "A2", inserted, "IN_FORCE_FROM", "Inserted", false);
        Dtos.ParagraphNotice earlierInsert = new Dtos.ParagraphNotice("a1", "A1", LocalDate.of(2026, 7, 1), "IN_FORCE", "Inserted", true);
        Dtos.ParagraphNotice changedLater = new Dtos.ParagraphNotice("a3", "A3", LocalDate.of(2028, 1, 1), "IN_FORCE_FROM", "Changed", false);
        Dtos.ParagraphNotice draftInsert = new Dtos.ParagraphNotice("d", "Draft", null, "DRAFT", "Inserted", false);
        assertEquals(LocalDate.of(2026, 7, 1), ViewService.insertedOn(List.of(insertedBy, earlierInsert, changedLater, draftInsert)));
        assertNull(ViewService.insertedOn(List.of(changedLater, draftInsert)), "a change, or an insert with no date, moves no start");
        assertNull(ViewService.insertedOn(null));
    }

    static LinkView link(String code, String relation, LocalDate effectiveOn) {
        return new LinkView(relation, "in", code, "Amendment", code, null, "In force", "IN_FORCE", effectiveOn);
    }

    @Test
    void amendmentsAreSplitByTheDayOnlyChangedByLinksCountAndEachListIsSoonestFirst() {
        List<LinkView> links = List.of(
                link("a3", "Changed by", LocalDate.of(2027, 1, 1)),
                link("a2", "Changed by", LocalDate.of(2026, 7, 1)),
                link("a1", "Changed by", LocalDate.of(2026, 1, 1)),
                link("draft", "Changed by", null),
                link("old", "Replaced", LocalDate.of(2020, 1, 1)),
                link("mine", "Changes", LocalDate.of(2020, 1, 1)));
        Dtos.AsOnView asOn = ViewService.asOn(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 12, 26), links);
        assertEquals(List.of("a1", "a2"), asOn.amendmentsInForce().stream().map(LinkView::code).toList());
        assertEquals(List.of("a3", "draft"), asOn.amendmentsNotYet().stream().map(LinkView::code).toList());
        assertFalse(asOn.isToday());
        assertEquals("Worked out from the dates we hold; it is not a record of what this site showed on that date.", asOn.note());
        assertTrue(ViewService.asOn(MARCH_31, MARCH_31, List.of()).isToday());
    }
}
