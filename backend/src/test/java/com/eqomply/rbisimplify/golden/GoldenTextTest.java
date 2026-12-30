package com.eqomply.rbisimplify.golden;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GoldenTextTest {
    @Test
    void normalisingForgivesWhatCopyingChanges() {
        assertEquals(GoldenText.normalise("The bank’s  “policy” — ₹5 crore¹."),
                GoldenText.normalise("The bank's \"policy\" - Rs. 5 crore"));
        assertEquals("a percent b", GoldenText.normalise("A per cent B"));
        assertEquals(GoldenText.normalise("banks shall report[3] frauds*"), GoldenText.normalise("Banks shall report frauds"));
    }

    @Test
    void wordsLeftOutMustStillBeFoundInOrder() {
        String text = "An NBFC shall ensure that the LSPs engaged by them and the DLAs engaged by the LSPs comply with these Directions.";
        assertTrue(GoldenText.containsInOrder(text, "shall ensure that the LSPs engaged by them and the DLAs ... comply with these Directions"));
        assertFalse(GoldenText.containsInOrder(text, "comply with these Directions ... shall ensure that the LSPs"), "order counts");
        assertFalse(GoldenText.containsInOrder(text, "shall ensure that the DLAs ... comply"), "every piece");
        assertTrue(GoldenText.containsInOrder(text, "shall ensure that the LSPs engaged by them…comply with these Directions"));
    }

    @Test
    void exactSpanIgnoresListMarkersAndJoiningWords() {
        assertTrue(GoldenText.sameSpan("(a) keep a register of complaints; and", "keep a register of complaints;"));
        assertTrue(GoldenText.sameSpan("Banks shall report frauds.", "Banks shall report frauds"));
        assertFalse(GoldenText.sameSpan("Banks shall report frauds within 14 days.", "Banks shall report frauds"));
        assertTrue(GoldenText.sameSpan("An NBFC shall ensure that X and Y comply with these Directions.",
                "An NBFC shall ensure that X ... comply with these Directions"));
        assertFalse(GoldenText.sameSpan("Also, an NBFC shall ensure that X and Y comply with these Directions.",
                "An NBFC shall ensure that X ... comply with these Directions"), "a fragment's quote must start where it starts");
    }

    @Test
    void paragraphPlaces() {
        GoldenText.Address gold = GoldenText.goldAddress("II", "6", "(2)");
        assertTrue(GoldenText.cites("6(2), 6(3)", gold));
        assertTrue(GoldenText.cites("6", gold), "a citation of the whole paragraph fits its clause");
        assertFalse(GoldenText.cites("6(3)", gold));
        assertFalse(GoldenText.cites("7", gold));
        assertTrue(GoldenText.cites("II/6(2)", gold));
        assertFalse(GoldenText.cites("IV/6", gold), "another chapter's 6");
        assertTrue(GoldenText.cites("Ch II, 6(2)(a)", gold));
        assertTrue(GoldenText.cites("3(3)(i) (para 8(7))", GoldenText.goldAddress(null, "3(3)", "(i)")), "a note in brackets isn't the address");
        assertTrue(GoldenText.cites("13A", GoldenText.goldAddress(null, "13A", "(4)")));
        assertTrue(GoldenText.cites("5.1", GoldenText.goldAddress("I", "5.1", "Note (i)")));
        assertFalse(GoldenText.cites("5", GoldenText.goldAddress("I", "5.1", null)));
        assertNull(GoldenText.goldAddress(null, "Annex II", null));
    }

    @Test
    void jaccardOfWords() {
        assertEquals(1.0, GoldenText.jaccard(GoldenText.tokens("Banks shall report."), GoldenText.tokens("banks SHALL report")));
        assertEquals(0.5, GoldenText.jaccard(GoldenText.tokens("a b"), GoldenText.tokens("a b c d")));
        assertEquals(0.0, GoldenText.jaccard(GoldenText.tokens(""), GoldenText.tokens("")));
    }
}
