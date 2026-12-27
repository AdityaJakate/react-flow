package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class DutyPhrasesTest {
    @ParameterizedTest(name = "board: {0}")
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "Put in place a Board approved policy on advertising | Board approved",
            "Have a Board-approved policy on collection and recovery | Board-approved",
            "The policy must be approved by the Board and reviewed yearly | approved by the Board",
            "Get it approved by its Board of Directors | approved by its Board of Directors",
            "Place the review before the Board of Directors | null",
            "Needs the prior approval of the Board | prior approval of the Board",
            "The Board shall approve the limits | Board shall approve",
            "Report breaches to the Board each quarter | null",
            "Bring new staff on board quickly | null",
            "Keep the loan file for eight years | null"
    })
    void boardApproval(String text, String words) {
        assertThat(DutyPhrases.boardApproval(text).orElse(null)).isEqualTo(words);
    }

    @ParameterizedTest(name = "reporting: {0}")
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "Report frauds to RBI within 7 days | Report frauds to RBI",
            "Report it to the Reserve Bank within a week | Report it to the Reserve Bank",
            "Submit the annual statement to the Reserve Bank of India | Submit the annual statement to the Reserve Bank of India",
            "Inform RBI before opening a branch | Inform RBI",
            "Intimate the RBI of any change in control | Intimate the RBI",
            "Send RBI the IO's details within five working days | Send RBI",
            "Give RBI the undertaking and auditor certificate | Give RBI",
            "Forward the details to the Reserve Bank within a month | Forward the details to the Reserve Bank",
            "File the quarterly return on the XBRL portal | File the quarterly return",
            "Send returns with RBI's regional office | Send returns",
            "Returns go to the RBI each month | Returns go to the RBI",
            "Return the title documents to the borrower within 30 days | null",
            "Report to the Board every quarter | null",
            "Submit the plan to the Board | null",
            "Return the original branch licence to RBI within 15 days | null",
            "File the annual CRAR return with NABARD | null",
            "Send NABARD the quarterly agenda return | null"
    })
    void reportingToRbi(String text, String words) {
        assertThat(DutyPhrases.reportingToRbi(text).orElse(null)).isEqualTo(words);
    }

    @Test
    void looksAtEveryTextAndSkipsMissingOnes() {
        assertThat(DutyPhrases.boardApproval(null, "plain words", "a Board approved policy")).contains("Board approved");
        assertThat(DutyPhrases.reportingToRbi((String) null)).isEmpty();
    }

    @Test
    void aReturnWhoseOtherTextNamesOnlyNabardIsNotReadAsReportingToRbi() {
        assertThat(DutyPhrases.reportingToRbi("File the CMA-1 return quarterly",
                "Submit the CMA-1 return on NABARD's ENSURE portal within 15 days")).isEmpty();
        assertThat(DutyPhrases.reportingToRbi("File annual capital return",
                "Send RBI's Regional Office the annual return, and copy NABARD")).contains("File annual capital return");
    }
}
