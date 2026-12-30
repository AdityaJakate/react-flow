package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.ParagraphIndex;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** When a deleted paragraph retires a duty. TEST DATA: the paragraphs were written for this test, not RBI's. */
class DutyTextFollowUpRulesTest {

    private static Obligation duty(String para) {
        Obligation o = new Obligation();
        o.para = para;
        return o;
    }

    @Test
    void aDutyIsRetiredOnlyWhenNoParagraphItCitesIsLeft() {
        // Chapter II's para 2 was deleted; Chapter I's para 2 is still there.
        ParagraphIndex after = new ParagraphIndex(List.of(
                new ParagraphIndex.Para("1", "c1", "Chapter I: Preliminary", "These Directions apply to NBFCs."),
                new ParagraphIndex.Para("2", "c1", "Chapter I: Preliminary", "The Board shall approve a policy.")), null);
        assertTrue(DutyTextFollowUp.citesStoredParagraph(duty("I/2"), after), "Chapter I's 2 is not the deleted one");
        assertTrue(DutyTextFollowUp.citesStoredParagraph(duty("2"), after), "a bare 2 may still be the one left: followed, not retired");
        assertFalse(DutyTextFollowUp.citesStoredParagraph(duty("II/2"), after));
        assertFalse(DutyTextFollowUp.citesStoredParagraph(duty("7"), after));
        assertEquals(List.of("2"), DutyTextFollowUp.citedKeys(duty("II/2")), "the key alone can't tell the chapters apart");
    }
}
