package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PenalisedThemeTest {
    /** Penalties under kyc in the register: 41(1) twice and 53. */
    private static final PenalisedTheme KYC = new PenalisedTheme().penalty("41(1)").penalty("53");

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "41(1) | true",
            "41 | true",
            "Para 53. | true",
            "12, 53 | true",
            "17(9) and 41(1) | true",
            "41(2) | false",
            "5 | false",
            "null | false"
    })
    void anObligationIsOnAPenalisedThemeWhenItCitesAPenalisedParagraph(String para, boolean expected) {
        assertThat(KYC.covers(para)).isEqualTo(expected);
    }

    @Test
    void aPenaltyWithNoParagraphCoversTheWholeDocument() {
        assertThat(new PenalisedTheme().penalty(null).covers("12")).isTrue();
        assertThat(new PenalisedTheme().penalty(" ").covers(null)).isTrue();
    }

    @Test
    void theDocumentsOwnPenaltyNotesCountButNotItsIntroduction() {
        PenalisedTheme notes = new PenalisedTheme().note(List.of("Introduction")).note(List.of("24(2)", "24(4)"));
        assertThat(notes.covers("24(4)")).isTrue();
        assertThat(notes.covers("Intro")).isFalse();
        assertThat(notes.covers("25")).isFalse();
        assertThat(new PenalisedTheme().covers("1")).isFalse();
    }
}
