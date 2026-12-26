package com.eqomply.rbisimplify.impact;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ParaMentionsTest {
    @Test
    void labelsSplitListsAndRanges() {
        assertThat(ParaMentions.labels("26, 27, 89 to 100")).containsExactly("26", "27", "89", "100");
        assertThat(ParaMentions.labels("101A to 101ZA")).containsExactly("101A", "101ZA");
        assertThat(ParaMentions.labels("6, 33, 45 to 49")).containsExactly("6", "33", "45", "49");
        assertThat(ParaMentions.labels("3(1)")).containsExactly("3(1)");
        assertThat(ParaMentions.labels(null)).isEmpty();
    }

    @Test
    void mentionsAreWholeParagraphNumbers() {
        String rbcA3 = "Removes paragraphs 26, 27 and 89 to 100 and adds Section J, paragraphs 100A to 100AB.";
        assertThat(ParaMentions.mentionedIn("26, 27, 89 to 100", rbcA3)).isTrue();
        assertThat(ParaMentions.mentionedIn("100A to 100AB", rbcA3)).isTrue();
        assertThat(ParaMentions.mentionedIn("101A to 101ZA", rbcA3)).isFalse();
        assertThat(ParaMentions.mentionedIn("6", "From 1 Jan 2026 the rules in paragraph 16 change")).isFalse();
        assertThat(ParaMentions.mentionedIn("6", "New definitions in 6(1A) and 6(2A)")).isTrue();
        assertThat(ParaMentions.mentionedIn("3(1)", "Paragraph 3(1) sets the chapters")).isTrue();
        assertThat(ParaMentions.mentionedIn("43", null)).isFalse();
    }
}
