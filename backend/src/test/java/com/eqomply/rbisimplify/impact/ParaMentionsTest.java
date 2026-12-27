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

    @org.junit.jupiter.params.ParameterizedTest(name = "{0} covers {1}: {2}")
    @org.junit.jupiter.params.provider.CsvSource(delimiter = '|', value = {
            "26, 27, 89 to 100 | 90 | true",
            "26, 27, 89 to 100 | 27 | true",
            "26, 27, 89 to 100 | 100 | true",
            "26, 27, 89 to 100 | 100A | false",
            "26, 27, 89 to 100 | 28 | false",
            "101A to 101ZA | 101A | true",
            "101A to 101ZA | 101C | true",
            "101A to 101ZA | 101Z | true",
            "101A to 101ZA | 101ZA | true",
            "101A to 101ZA | 101ZB | false",
            "101A to 101ZA | 101 | false",
            "100A to 100AB | 100D | true",
            "100A to 100AB | 100S | true",
            "6, 33, 45 to 49 | 46(2) | true",
            "41(1) | 41 | true",
            "41 | 41(1) | true",
            "5(3) | 5(1) | false",
            "3(1) | 3(1) | true",
            "27A | 27 | false",
            "Ch IIIA | 3 | false",
            "1 to 20240101000000 | 5 | true",
            "09 to 12 | 10 | true"
    })
    void labelsCoverParagraphs(String label, String no, boolean expected) {
        assertThat(ParaMentions.covers(label, no)).isEqualTo(expected);
    }

    @org.junit.jupiter.params.ParameterizedTest(name = "{0} covers all of {1}: {2}")
    @org.junit.jupiter.params.provider.CsvSource(delimiter = '|', value = {
            "41|41|true", "41|41(1)|true", "41(1)|41|false", "41(1)|41(1)(a)|true", "40 to 45|41(2)|true",
            "4(ix), 9|9|true", "4(ix), 9|4|false", "101A to 101ZA|101C|true"})
    void aLabelCoversAWholeParagraphOnlyWhenItNamesItOrWhatItSitsIn(String label, String no, boolean expected) {
        assertThat(ParaMentions.coversWhole(label, no)).isEqualTo(expected);
    }

    @Test
    void citationsNeedTheWordParagraph() {
        String nt13539 = "Paragraphs 12, 24 and 31 are replaced, paragraph 15(4) and paragraphs 25, 26 and 30 are deleted.";
        assertThat(ParaMentions.citedIn(nt13539, "24")).isTrue();
        assertThat(ParaMentions.citedIn(nt13539, "15")).isTrue();
        assertThat(ParaMentions.citedIn(nt13539, "30")).isTrue();
        assertThat(ParaMentions.citedIn(nt13539, "13")).isFalse();
        assertThat(ParaMentions.citedIn("Effective from 1 April 2026, 12 banks must comply.", "12")).isFalse();
        assertThat(ParaMentions.citedIn("Removes paras 89 to 100.", "95")).isTrue();
        assertThat(ParaMentions.citedIn("Para 41(1) on periodic updation is changed.", "41(1)")).isTrue();
    }

    @Test
    void anInsertionPointIsNotAChangedParagraph() {
        String nt13212 = "Paragraph 60A, under a new heading H, is inserted after paragraph 60 of the Directions.";
        assertThat(ParaMentions.citedIn(nt13212, "60")).isFalse();
        assertThat(ParaMentions.citedIn(nt13212, "60A")).isTrue();
        assertThat(ParaMentions.citedIn("An Explanation is inserted after sub-paragraph (9) of paragraph 63.", "63(1)")).isTrue();
    }
}
