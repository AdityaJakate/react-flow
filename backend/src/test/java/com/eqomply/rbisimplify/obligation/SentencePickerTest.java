package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SentencePickerTest {
    static final String KYC = "Periodic updation of KYC shall be carried out at least once in every two years for high risk customers. "
            + "Provided that a self-declaration from the customer shall be enough where there is no change in the KYC information. "
            + "The RE shall keep a record of the updation. Rs. 50 is the fee for a copy, i.e. the cost of printing.";

    @Test
    void picksTheSentenceThatSetsTheDutyAndKeepsItsProviso() {
        QuoteSpan s = SentencePicker.pick(KYC, "Update KYC of high risk customers every two years", "Update high risk customers' KYC at least every two years.");
        assertEquals("Periodic updation of KYC shall be carried out at least once in every two years for high risk customers. "
                + "Provided that a self-declaration from the customer shall be enough where there is no change in the KYC information.", s.in(KYC));
    }

    @Test
    void picksALaterSentenceByTheDutysWords() {
        QuoteSpan s = SentencePicker.pick(KYC, "Keep a record of each KYC updation", "Record every updation.");
        assertEquals("The RE shall keep a record of the updation.", s.in(KYC));
    }

    @Test
    void doesNotSplitAfterRsOrIe() {
        List<QuoteSpan> units = SentencePicker.units(KYC);
        assertEquals("Rs. 50 is the fee for a copy, i.e. the cost of printing.", units.get(units.size() - 1).in(KYC));
        assertEquals(4, units.size());
    }

    @Test
    void splitsListItemsAndSemicolons() {
        String body = "The Board shall approve a policy covering: (a) the limits on exposure to a single borrower; "
                + "(b) the limits on unsecured advances; and (c) the review of the policy every year.";
        List<String> pieces = SentencePicker.units(body).stream().map(u -> u.in(body)).toList();
        assertEquals(List.of("The Board shall approve a policy covering:", "(a) the limits on exposure to a single borrower;",
                "(b) the limits on unsecured advances;", "and (c) the review of the policy every year."), pieces);
        assertEquals("(b) the limits on unsecured advances;",
                SentencePicker.pick(body, "Set limits on unsecured advances", "The policy sets limits on unsecured advances.").in(body));
        assertFalse(SentencePicker.units("as per paragraph 6(a) above, banks shall comply.").size() > 1, "6(a) inside a sentence is no list item");
    }

    @Test
    void usesTheAisOwnQuoteWhenItIsWordForWord() {
        QuoteSpan s = SentencePicker.pick(KYC, "Keep a record", "Record it.", "Periodic updation of KYC shall be carried out at least once in every two years for high risk customers.", null);
        assertTrue(s.in(KYC).startsWith("Periodic updation of KYC shall be carried out at least once in every two years"), "not the best by words, but the AI's");
        assertTrue(s.in(KYC).endsWith("no change in the KYC information."), "its proviso comes with it");
        QuoteSpan made = SentencePicker.pick(KYC, "Keep a record of each KYC updation", "Record it.", "The RE shall file the updation with RBI.", null);
        assertEquals("The RE shall keep a record of the updation.", made.in(KYC), "a quote not in the text is ignored");
    }

    @Test
    void staysInsideTheGivenSpan() {
        int from = KYC.indexOf("The RE shall keep");
        QuoteSpan within = new QuoteSpan(from, KYC.length());
        QuoteSpan s = SentencePicker.pick(KYC, "Update KYC of high risk customers every two years", null, null, within);
        assertTrue(s.start() >= from, s.in(KYC));
    }

    @Test
    void anEmptyParagraphHasNoSentence() {
        assertNull(SentencePicker.pick(" ", "t", "p"));
        assertNull(SentencePicker.pick(null, "t", "p"));
    }
}
