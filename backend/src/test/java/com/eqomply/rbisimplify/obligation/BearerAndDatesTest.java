package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** C3 bearer rules and C4 three dates. */
class BearerAndDatesTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "The Reserve Bank shall publish the list of such entities on its website.|rbi",
            "RBI may, if it considers necessary, call for further information.|rbi",
            "The Reserve Bank of India will review the limits every year.|rbi",
            "Banks shall report every fraud to the Reserve Bank within 14 days.|entity",
            "An NBFC shall, with the prior approval of the Reserve Bank, open a branch.|entity",
            "The statutory auditor shall certify the return.|auditor",
            "The auditors shall report any deviation to the Audit Committee.|auditor",
            "The internal auditor shall review compliance every quarter.|entity",
            "The borrower shall submit a stock statement every month.|customer",
            "The customer should keep the card PIN secret.|customer",
            "The bank shall ensure that the borrower signs every page.|entity",
            "The Government shall bear the cost of the scheme.|other_body",
            "The Ombudsman shall pass an award within 30 days.|other_body",
            "(ii) Where the Reserve Bank directs, the bank shall close the account.|entity",
            "Provided that the Reserve Bank may relax the limit in deserving cases.|rbi",
            "The Board of the bank shall approve the policy.|entity",
            "Credit information companies shall correct the record within 30 days.|other_body",
            "Every regulated entity shall maintain records of all transactions.|entity",
            "Interest shall be calculated on daily balances.|entity",
            "The loan agreement with the borrower shall contain clauses for audit.|entity",
            "The alerts received by the customer shall identify the merchant name.|entity",
            "The customer shall be promptly notified about the status of the transaction.|entity",
            "Compliance to RBI inspection reports shall be communicated to RBI.|entity",
            "RBI shall be informed of every fraud within a week.|entity",
            "The return shall be certified by the statutory auditor.|auditor",
            "The borrower shall be liable to pay the penal charges.|customer",
            "Customers who wish to close the account should give notice.|customer",
            "In cases where customers are required to deal with an agent, the bank shall add a clause to the contract.|entity",
            "The Customer Acceptance Policy shall not result in denial of banking services.|entity",
            "Where the Reserve Bank so directs, the NBFC shall stop the scheme.|entity",
            "The business done through brokers shall be audited by the concurrent auditors who audit the treasury.|auditor"})
    void theSubjectOfTheSentenceSaysWhoMustDoIt(String sentence, String bearer) {
        assertEquals(bearer, BearerRules.of(sentence), sentence);
    }

    @Test
    void theAiMayNameAnotherBearerOnlyWhenTheRulesFindTheEntity() {
        assertEquals("rbi", BearerRules.decide("The Reserve Bank shall publish it.", "entity"), "the rules win when they find someone else");
        assertEquals("customer", BearerRules.decide("Each applicant shall be given a copy.", "customer"));
        assertEquals("entity", BearerRules.decide("Banks shall do it.", "nonsense"));
        assertEquals("other_body", BearerRules.known("Other body"));
        assertNull(BearerRules.known("board"));
        assertEquals("RBI", BearerRules.label("rbi"));
        assertEquals("The entity", BearerRules.label(null));
    }

    @Test
    void aDutyLeavesTheRegisterWhenItIsNotTheEntitys() {
        Obligation o = new Obligation();
        o.dueKind = DueKind.UNDATED;
        assertTrue(Register.counts(o, true));
        o.bearer = BearerRules.RBI;
        assertFalse(o.entityDuty());
        assertFalse(Register.counts(o, true), "kept, but not in the register");
    }

    // ---------- C4 ----------

    @Test
    void theDutysOwnWordsComeFirstThenItsParagraphThenItsDueStartThenTheDocument() {
        LocalDate issued = LocalDate.of(2026, 3, 1);
        InForceDates.DocumentDates doc = new InForceDates.DocumentDates(issued, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 7, 1),
                Map.of("5", LocalDate.of(2026, 10, 1)));

        Obligation own = duty("3", "Banks shall, with effect from January 1, 2027, report frauds online.", null);
        assertEquals(LocalDate.of(2027, 1, 1), InForceDates.of(own, doc).inForceFrom());

        Obligation para = duty("5(ii)", "Banks shall report frauds online.", null);
        assertEquals(LocalDate.of(2026, 10, 1), InForceDates.of(para, doc).inForceFrom(), "the cited paragraph's own start");

        Obligation due = duty("3", "Banks shall report frauds online.", null);
        due.effectiveFrom = LocalDate.of(2026, 9, 1);
        assertEquals(LocalDate.of(2026, 9, 1), InForceDates.of(due, doc).inForceFrom());

        Obligation commences = duty("3", "Banks shall report frauds online.", null);
        assertEquals(LocalDate.of(2026, 7, 1), InForceDates.of(commences, doc).inForceFrom(), "the document's commencement sentence");

        InForceDates.DocumentDates noText = new InForceDates.DocumentDates(issued, LocalDate.of(2026, 4, 1), null, Map.of());
        assertEquals(LocalDate.of(2026, 4, 1), InForceDates.of(commences, noText).inForceFrom(), "the effective date");
        InForceDates.DocumentDates bare = new InForceDates.DocumentDates(issued, null, null, Map.of());
        InForceDates.Dates d = InForceDates.of(commences, bare);
        assertEquals(issued, d.inForceFrom(), "the issue date");
        assertEquals(issued, d.issuedOn());
    }

    @Test
    void theCommencementSentenceIsReadFromTheText() {
        LocalDate issued = LocalDate.of(2026, 10, 19);
        assertEquals(issued, InForceDates.commencement(List.of("1. Short title.", "(ii) The amended instructions shall come into effect immediately upon issuance."), issued));
        assertEquals(LocalDate.of(2027, 4, 1), InForceDates.commencement(
                List.of("These Directions shall come into force on April 1, 2027."), issued));
        assertEquals(issued, InForceDates.commencement(List.of("This circular takes effect with immediate effect."), issued));
        assertNull(InForceDates.commencement(List.of("These Directions shall come into force on such date as may be notified."), issued));
        assertNull(InForceDates.commencement(List.of("Banks shall report frauds."), issued));
        assertEquals(LocalDate.of(2026, 12, 1), InForceDates.ownStart("Applicable w.e.f. 1 December 2026 for all banks."));
        assertNull(InForceDates.ownStart("Within 30 days from the date of detection."));
    }

    @Test
    void theFirstDueDateIsAFixedDateOrARecurringDutysFirstDayAfterItStarts() {
        assertEquals(LocalDate.of(2027, 3, 31), InForceDates.firstDueOn(DueRule.fixed(LocalDate.of(2027, 3, 31)), LocalDate.of(2026, 1, 1)));
        DueRule quarterly = DueRule.recurring(DueFrequency.QUARTERLY, "By the 15th of the month after each quarter");
        LocalDate first = InForceDates.firstDueOn(quarterly, LocalDate.of(2027, 4, 1));
        assertNotNull(first, quarterly.toString());
        assertFalse(first.isBefore(LocalDate.of(2027, 4, 1)));
        assertEquals(15, first.getDayOfMonth());
        assertNull(InForceDates.firstDueOn(DueRule.event(14, "detection"), LocalDate.of(2027, 4, 1)), "no exact day");
        assertNull(InForceDates.firstDueOn(null, LocalDate.of(2027, 4, 1)));
    }

    private static Obligation duty(String para, String quote, String dueText) {
        Obligation o = new Obligation();
        o.para = para;
        o.quote = quote;
        o.dueText = dueText;
        o.dueKind = DueKind.UNDATED;
        return o;
    }
}
