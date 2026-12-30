package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.ParagraphIndex;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** What the AI checker sends and how it reads the answer. */
class AiCheckServiceTest {
    @Test
    void onlyTheThreeVerdictsAreKept() {
        assertEquals("supports", AiCheckService.verdict("Supports"));
        assertEquals("does_not_support", AiCheckService.verdict("does not support"));
        assertEquals("partly", AiCheckService.verdict(" partly "));
        assertNull(AiCheckService.verdict("maybe"));
        assertNull(AiCheckService.verdict(null));
    }

    @Test
    void thePromptHoldsTheDutyItsExactSentenceAndItsParagraph() {
        Obligation o = new Obligation();
        o.title = "Report frauds within 14 days";
        o.plain = "Report each fraud to RBI within 14 days.";
        o.dueText = "within 14 days";
        o.para = "2";
        o.address = "Para 2";
        o.quote = "An NBFC shall report every fraud within 14 days.";
        ParagraphIndex index = new ParagraphIndex(List.of(new ParagraphIndex.Para("2", "c1", null,
                "An NBFC shall report every fraud within 14 days. It shall keep a copy.")), null);
        String p = AiCheckService.prompt(o, index);
        assertTrue(p.contains("Duty: Report frauds within 14 days"));
        assertTrue(p.contains("RBI's sentence (Para 2):\nAn NBFC shall report every fraud within 14 days."));
        assertTrue(p.contains("The paragraph it is in:\nAn NBFC shall report every fraud within 14 days. It shall keep a copy."));
        o.quote = null;
        assertNull(AiCheckService.prompt(o, index), "no sentence, nothing to check");
    }
}
