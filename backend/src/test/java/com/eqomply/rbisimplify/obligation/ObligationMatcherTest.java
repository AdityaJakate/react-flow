package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class ObligationMatcherTest {
    record Item(String title, String para) {}

    static final Function<Item, ObligationMatcher.Key> KEY = i -> ObligationMatcher.Key.of(i.title(), i.para());

    static List<ObligationMatcher.Match<Item, Item>> match(List<Item> old, List<Item> now) {
        return ObligationMatcher.match(old, KEY, now, KEY);
    }

    @Test
    void theSameTitleMatchesWhateverTheParagraphs() {
        var m = match(List.of(new Item("Report frauds to RBI within 14 days", "12")),
                List.of(new Item("report frauds to RBI, within 14 days.", "13")));
        assertEquals(1, m.size());
        assertTrue(m.get(0).matched());
    }

    @Test
    void similarTitlesMatchOnlyWithTheSameParagraphs() {
        Item old = new Item("Report frauds to RBI within 14 days", "12, 14");
        var same = match(List.of(old), List.of(new Item("Report all frauds to the RBI within 14 days", "14,12")));
        assertTrue(same.get(0).matched());
        var other = match(List.of(old), List.of(new Item("Report all frauds to the RBI within 14 days", "15")));
        assertEquals(2, other.size(), "a new duty and a retired one");
        assertFalse(other.get(0).matched());
    }

    @Test
    void titlesWithLittleInCommonDoNotMatch() {
        var m = match(List.of(new Item("Keep a fraud register", "12")), List.of(new Item("Report frauds to RBI within 14 days", "12")));
        assertEquals(2, m.size());
    }

    @Test
    void theBestPairWinsAndEachSideIsUsedOnce() {
        Item a = new Item("Review the KYC policy every year", "6");
        Item b = new Item("Review the KYC policy", "6");
        var m = match(List.of(a, b), List.of(new Item("Review the KYC policy", "6"), new Item("Review KYC policy every year", "6")));
        assertSame(b, m.get(0).existing(), "the exact title goes to the exact match");
        assertSame(a, m.get(1).existing());
        assertEquals(2, m.size());
    }

    @Test
    void newAndRetiredAreReported() {
        var m = match(List.of(new Item("Old duty", "1")), List.of(new Item("New duty about something else", "2")));
        assertNull(m.get(0).existing());
        assertNotNull(m.get(0).incoming());
        assertNull(m.get(1).incoming());
        assertNotNull(m.get(1).existing());
    }

    @Test
    void wordOverlap() {
        assertEquals(0.5, ObligationMatcher.jaccard(java.util.Set.of("a", "b", "c"), java.util.Set.of("a", "b", "d")), 1e-9);
    }
}
