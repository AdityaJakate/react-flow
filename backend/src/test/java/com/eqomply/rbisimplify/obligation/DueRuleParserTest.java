package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The due wordings below are the commonest ones in the AI obligations on 26 Dec 2026. */
class DueRuleParserTest {

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', nullValues = "-", textBlock = """
            # due text                              | title                                  | kind         | frequency   | within | event                                   | due on     | from
            By September 30, 2027                   | Reverse the income                     | fixed        | -           | -      | -                                       | 2027-09-30 | -
            Before April 1, 2027                    | Update the policy                      | fixed        | -           | -      | -                                       | 2027-04-01 | -
            By June 30, 2026                        | File the return                        | fixed        | -           | -      | -                                       | 2026-06-30 | -
            Not later than 31 March 2027            | Submit the plan                        | fixed        | -           | -      | -                                       | 2027-03-31 | -
            January 1, 2027                         | Classify loans under the new rules     | ongoing      | -           | -      | -                                       | -          | 2027-01-01
            April 1, 2027                           | Apply the revised Directions           | takes_effect | -           | -      | -                                       | -          | 2027-04-01
            From April 1, 2026                      | Follow the new disclosure format       | takes_effect | -           | -      | -                                       | -          | 2026-04-01
            From July 1, 2026                       | Report exposures in the new return     | ongoing      | -           | -      | -                                       | -          | 2026-07-01
            2026-07-01                              | Apply these rules                      | takes_effect | -           | -      | -                                       | -          | 2026-07-01
            December 05, 2025                       | Keep the board policy                  | ongoing      | -           | -      | -                                       | -          | 2025-12-05
            'April 10, 2026, or at renewal if earlier' | Revise the agreement                | ongoing      | -           | -      | -                                       | -          | 2026-04-10
            From FY ending March 31, 2026           | Disclose in the notes                  | ongoing      | -           | -      | -                                       | -          | 2026-03-31
            Within 30 days                          | Report the change                      | event        | -           | 30     | -                                       | -          | -
            Within 14 days of classification        | Report the fraud                       | event        | -           | 14     | classification                          | -          | -
            Within 30 calendar days                 | Resolve the complaint                  | event        | -           | 30     | -                                       | -          | -
            Within seven days of the written request | Give the copy                         | event        | -           | 7      | the written request                     | -          | -
            Within a fortnight                      | Inform RBI                             | event        | -           | 14     | -                                       | -          | -
            Within a week of detection              | Report the incident                    | event        | -           | 7      | detection                               | -          | -
            Within a day                            | Freeze the account                     | event        | -           | 1      | -                                       | -          | -
            Within two weeks of the change          | Update the register                    | event        | -           | 14     | the change                              | -          | -
            Within three working days               | Credit the account                     | event        | -           | -      | Within three working days               | -          | -
            Within one month of year end            | Send the certificate                   | event        | -           | -      | Within one month of year end            | -          | -
            Within six hours of detection           | Report the incident                    | event        | -           | -      | Within six hours of detection           | -          | -
            Within 30 days of each half-year        | Publish the disclosure                 | event        | -           | 30     | each half-year                          | -          | -
            Quarterly                               | Review the portfolio                   | recurring    | quarterly   | -      | -                                       | -          | -
            Every quarter                           | Report to the Board                    | recurring    | quarterly   | -      | -                                       | -          | -
            At least quarterly                      | Test the controls                      | recurring    | quarterly   | -      | -                                       | -          | -
            Monthly                                 | Submit the return                      | recurring    | monthly     | -      | -                                       | -          | -
            'Monthly, by the 5th'                   | Submit the statement                   | recurring    | monthly     | -      | by the 5th                              | -          | -
            'Quarterly, by the 7th of the following month' | File the return                 | recurring    | quarterly   | -      | by the 7th of the following month       | -          | -
            'Quarterly, within 15 days of quarter end' | File the return                    | recurring    | quarterly   | 15     | within 15 days of quarter end           | -          | -
            By the 15th of the month after each quarter | Submit the return                  | recurring    | quarterly   | -      | By the 15th of the month after each quarter | -      | -
            Annually                                | Review the policy                      | recurring    | annual      | -      | -                                       | -          | -
            Every year                              | Renew the approval                     | recurring    | annual      | -      | -                                       | -          | -
            At least annually                       | Review the framework                   | recurring    | annual      | -      | -                                       | -          | -
            At least once a year                    | Hold the meeting                       | recurring    | annual      | -      | -                                       | -          | -
            Each financial year                     | Get the certificate                    | recurring    | annual      | -      | -                                       | -          | -
            Yearly                                  | Rotate the auditors                    | recurring    | annual      | -      | -                                       | -          | -
            Half-yearly                             | Publish the disclosures                | recurring    | half_yearly | -      | -                                       | -          | -
            Every six months                        | Review risk categories                 | recurring    | half_yearly | -      | -                                       | -          | -
            Daily                                   | Check the sanctions lists              | recurring    | daily       | -      | -                                       | -          | -
            Weekly                                  | Reconcile the accounts                 | recurring    | weekly      | -      | -                                       | -          | -
            Fortnightly                             | Report the position                    | recurring    | fortnightly | -      | -                                       | -          | -
            Every Friday                            | Report the reserve                     | recurring    | weekly      | -      | Every Friday                            | -          | -
            'Daily; fortnightly to RBI'             | Maintain the ratio                     | recurring    | daily       | -      | fortnightly to RBI                      | -          | -
            Every 3 years                           | Get a fresh valuation                  | recurring    | -           | -      | Every 3 years                           | -          | -
            Once in three years                     | Re-verify the KYC                      | recurring    | -           | -      | Once in three years                     | -          | -
            Ongoing                                 | Keep records                           | ongoing      | -           | -      | -                                       | -          | -
            At all times                            | Maintain the minimum capital           | ongoing      | -           | -      | -                                       | -          | -
            Continuously                            | Monitor transactions                   | ongoing      | -           | -      | -                                       | -          | -
            24x7                                    | Keep the helpline open                 | ongoing      | -           | -      | -                                       | -          | -
            At sanction                             | Give the Key Facts Statement           | event        | -           | -      | At sanction                             | -          | -
            At onboarding                           | Complete customer due diligence        | event        | -           | -      | At onboarding                           | -          | -
            Each transfer                           | Report the transfer                    | event        | -           | -      | Each transfer                           | -          | -
            Before launch                           | Get Board approval                     | event        | -           | -      | Before launch                           | -          | -
            Immediately                             | Stop the transaction                   | event        | -           | -      | Immediately                             | -          | -
            Same day                                | Credit the refund                      | event        | -           | -      | Same day                                | -          | -
            On each claim                           | Settle the claim                       | event        | -           | -      | On each claim                           | -          | -
            Each instance                           | Record the breach                      | event        | -           | -      | Each instance                           | -          | -
            Before declaring dividend               | Check the conditions                   | event        | -           | -      | Before declaring dividend               | -          | -
            By the next reporting date              | Correct the return                     | event        | -           | -      | By the next reporting date              | -          | -
            On request                              | Share the records                      | event        | -           | -      | On request                              | -          | -
            After 90 days                           | Classify as NPA                        | event        | -           | -      | After 90 days                           | -          | -
            30 days                                 | Give notice                            | event        | -           | -      | 30 days                                 | -          | -
            Periodically                            | Review the limits                      | undated      | -           | -      | -                                       | -          | -
            Regularly                               | Train the staff                        | undated      | -           | -      | -                                       | -          | -
            As set by the Board                     | Fix the limits                         | undated      | -           | -      | -                                       | -          | -
            -                                       | Keep a Board approved policy           | undated      | -           | -      | -                                       | -          | -
            -                                       | Report frauds to RBI within 14 days    | event        | -           | 14     | -                                       | -          | -
            -                                       | Check UNSC sanctions lists daily       | recurring    | daily       | -      | -                                       | -          | -
            -                                       | Review the policy every year           | recurring    | annual      | -      | -                                       | -          | -
            Periodically                            | Review risk ratings at least every six months | recurring | half_yearly | -   | -                                       | -          | -
            -                                       | Repay in equated monthly instalments   | undated      | -           | -      | -                                       | -          | -
            -                                       | Publish the annual report              | undated      | -           | -      | -                                       | -          | -
            """)
    void readsTheDueRule(String dueText, String title, String kind, String frequency, Integer within, String event,
                         LocalDate dueOn, LocalDate from) {
        DueRule r = DueRuleParser.parse(dueText, title, null, "12");
        assertAll(
                () -> assertEquals(kind, r.kind().dbValue(), "kind"),
                () -> assertEquals(frequency, r.frequency() == null ? null : r.frequency().dbValue(), "frequency"),
                () -> assertEquals(within, r.withinDays(), "within days"),
                () -> assertEquals(event, r.event(), "event"),
                () -> assertEquals(dueOn, r.dueOn(), "due on"),
                () -> assertEquals(from, r.effectiveFrom(), "effective from"),
                () -> assertEquals(dueText, r.text(), "the original wording is kept"),
                () -> assertEquals("12", r.para()));
    }

    @Test
    void keepsAnAsOnDateApartFromTheDeadline() {
        DueRule r = DueRuleParser.parse("Annually, as on March 31", "Report the exposures", null, "5");
        assertEquals(DueKind.RECURRING, r.kind());
        assertEquals(DueFrequency.ANNUAL, r.frequency());
        assertEquals("March 31", r.referenceDate());
        assertNull(r.dueOn());
    }

    @Test
    void readsAnAsAtDateInThePlainText() {
        DueRule r = DueRuleParser.parse(null, "Report large exposures", "Exposures are measured as at 31 March each year.", null);
        assertEquals("31 March", r.referenceDate());
    }

    @Test
    void theFirstCitedParagraphIsKept() {
        assertEquals("12", DueRuleParser.parse("Quarterly", "x", null, "12, 14").para());
        assertEquals("Ch IIIA", DueRuleParser.parse(null, "x", null, "Ch IIIA").para());
        assertNull(DueRuleParser.parse(null, "x", null, null).para());
    }

    @Test
    void takesTheDueStepOutOfTheSteps() {
        DueRuleParser.DueStep s = DueRuleParser.takeDueStep(List.of("Read the draft", "Due: Within 30 days", "Due: twice"));
        assertEquals("Within 30 days", s.dueText());
        assertEquals(List.of("Read the draft", "Due: twice"), s.otherSteps(), "only the first due step is taken");
        assertNull(DueRuleParser.takeDueStep(null).dueText());
    }

    @Test
    void aSetDueDateIsFixed() {
        DueRule r = DueRuleParser.fixed(LocalDate.of(2026, 12, 31), null, "101A");
        assertEquals(DueKind.FIXED, r.kind());
        assertEquals(LocalDate.of(2026, 12, 31), r.dueOn());
        assertEquals("101A", r.para());
    }
}
