package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DutyChecksTest {
    static final Instant NOW = Instant.parse("2026-12-28T00:00:00Z");
    static final String PARA = "Banks shall report frauds of Rs. 1 crore and above to RBI within 14 days of detection. "
            + "Frauds below that amount shall be reported in the quarterly return.";
    final ParagraphIndex text = new ParagraphIndex(List.of(new ParagraphIndex.Para("8", "c2", "Chapter II", PARA)), null);

    Obligation duty(String title, String plain, String due) {
        Obligation o = new Obligation();
        o.source = Obligation.SOURCE_AI;
        o.para = "8";
        o.title = title; o.plain = plain; o.dueText = due;
        QuoteAnchor.Anchor a = QuoteAnchor.anchor(List.of(text), "8", null, null, title, plain);
        o.applyAnchor(a, NOW);
        return o;
    }

    @Test
    void aDutyThatKeepsRbisWordsPassesEveryCheck() {
        Obligation o = duty("Report frauds of ₹1 crore or more within 14 days", "Banks must report such frauds to RBI within 14 days.", "within 14 days of detection");
        ObligationChecks.refresh(o, new CitedText(List.of(text)), true, false, NOW);
        assertEquals(new DutyChecks(true, true, true, true, List.of()), o.checks());
        assertTrue(o.quoteVerified);
        assertTrue(o.autoChecked());
        assertEquals(SourceTag.Kind.AUTO_CHECKED, SourceTag.of(o).kind());
    }

    @Test
    void eachFailureIsSaidInPlainWords() {
        Obligation o = duty("Report frauds of ₹5 crore or more within 14 days", "Banks may report frauds to RBI.", "as soon as possible-ish");
        ObligationChecks.refresh(o, new CitedText(List.of(text)), true, false, NOW);
        DutyChecks c = o.checks();
        assertEquals(Boolean.TRUE, c.sentenceFound());
        assertEquals(Boolean.FALSE, c.factsMatch());
        assertEquals(Boolean.FALSE, c.meaningKept());
        assertTrue(c.problems().contains("Not in RBI's text: ₹5 crore"), c.problems().toString());
        assertTrue(c.problems().contains("Meaning flipped: shall became may"), c.problems().toString());
        assertEquals(SourceTag.Kind.AI_UNCHECKED, SourceTag.of(o).kind());
    }

    @Test
    void aChangedParagraphFailsTheSentenceCheck() {
        Obligation o = duty("Report frauds of ₹1 crore or more within 14 days", "Banks must report within 14 days.", null);
        ParagraphIndex changed = new ParagraphIndex(List.of(new ParagraphIndex.Para("8", "c2", "Chapter II", PARA + " A new sentence.")), null);
        ObligationChecks.refresh(o, new CitedText(List.of(changed)), true, false, NOW);
        assertEquals(Boolean.FALSE, o.checks().sentenceFound());
        assertFalse(o.quoteVerified, "a quote whose paragraph changed is no longer shown");
        assertTrue(o.checks().problems().contains(DutyChecks.SENTENCE_NOT_FOUND));
    }

    @Test
    void withNoTextTheChecksSayCantCheckAndNeverPass() {
        Obligation o = new Obligation();
        o.source = Obligation.SOURCE_AI; o.para = "8"; o.title = "Report frauds within 14 days"; o.plain = "Banks must report frauds.";
        o.quote = PARA;
        o.applyAnchor(QuoteAnchor.anchor(List.of(), "8", PARA, null, o.title, o.plain), NOW);
        ObligationChecks.refresh(o, CitedText.NONE, false, false, NOW);
        assertNull(o.checks().sentenceFound(), "can't check: RBI's text isn't stored");
        assertEquals(Boolean.TRUE, o.checks().factsMatch(), "the stored quote stands in for the text");
        assertEquals(Boolean.TRUE, o.checks().meaningKept());
        assertEquals(DutyChecks.NO_TEXT, o.checks().problems().get(0));
        assertFalse(o.autoChecked());
        assertEquals(PARA.substring(0, PARA.indexOf("detection.") + "detection.".length()), o.quoteSentence());
    }

    @Test
    void anOlderQuoteInADocumentThatRepeatsNumbersWaitsForTheReanchorJob() {
        Obligation o = new Obligation();
        o.source = Obligation.SOURCE_AI; o.para = "8"; o.title = "Report frauds"; o.quote = PARA; o.quoteVerified = true;
        ObligationChecks.refresh(o, new CitedText(List.of(text)), true, true, NOW);
        assertTrue(o.awaitingReanchor);
        assertTrue(o.checks().problems().contains(DutyChecks.AWAITING_REANCHOR));
        assertFalse(com.eqomply.rbisimplify.document.DtoMapper.showsQuote(o), "its quote is hidden");
    }

    @Test
    void anUnreadDueWordingFails() {
        assertFalse(DueRuleParser.readsDueText("as the Board thinks fit"));
        assertTrue(DueRuleParser.readsDueText("within 14 days"));
        assertTrue(DueRuleParser.readsDueText(null), "no due wording is nothing to read");
    }
}
