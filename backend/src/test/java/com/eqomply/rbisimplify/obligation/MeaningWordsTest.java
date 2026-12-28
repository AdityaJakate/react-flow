package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MeaningWordsTest {
    @Test
    void aShallNotMustStayAMustNot() {
        String rbi = "An NBFC shall not deploy any technology-based mechanism that restricts access to the borrower's device.";
        assertEquals(MeaningWords.Status.PASS, MeaningWords.check(rbi, "Don't lock borrowers' phones. The NBFC must not restrict access to the device.").status());
        MeaningWords.Result dropped = MeaningWords.check(rbi, "Use technology to manage access to the borrower's device.");
        assertEquals(MeaningWords.Status.FAIL, dropped.status());
        assertEquals(List.of("Meaning word dropped: shall not"), dropped.problems());
        assertFalse(dropped.passed());
    }

    @Test
    void shallTurnedIntoMayAlwaysFails() {
        String rbi = "The bank shall obtain the approval of its Board for the policy.";
        assertEquals(MeaningWords.Status.PASS, MeaningWords.check(rbi, "Get the Board's approval for the policy.").status(),
                "an instruction keeps the must");
        assertEquals(List.of("Meaning flipped: shall became may"), MeaningWords.check(rbi, "The bank may get Board approval.").problems());
        assertEquals(MeaningWords.Status.PASS, MeaningWords.check(rbi, "The bank must, and may delegate nothing, get Board approval.").status());
        assertEquals(List.of("Meaning flipped: shall became may"), MeaningWords.check(rbi, "Board approval can be obtained", "Plain.").problems(),
                "a may word in the title, the instruction itself, counts");
        assertEquals(MeaningWords.Status.PASS, MeaningWords.check(rbi, "Get Board approval", "Then the deputy can sign it.").status(),
                "a \"can\" about another part of the duty is not a softened shall");
    }

    @Test
    void mayStaysAMay() {
        String rbi = "The bank may, at its discretion, permit prepayment without any charge.";
        assertEquals(MeaningWords.Status.PASS, MeaningWords.check(rbi, "Banks can allow prepayment without a charge.").status());
        assertEquals(List.of("Meaning flipped: may became must"), MeaningWords.check(rbi, "Banks must allow free prepayment.").problems());
        assertEquals(List.of("Meaning word dropped: may"), MeaningWords.check(rbi, "Allow prepayment without a charge.").problems());
    }

    @Test
    void limitsKeepTheirDirection() {
        String ceiling = "The exposure to a single counterparty shall not exceed 20 per cent of the eligible capital base.";
        assertEquals(MeaningWords.Status.PASS, MeaningWords.check(ceiling, "Keep single counterparty exposure up to 20% of capital.").status(),
                "shall not exceed is a ceiling, not a prohibition");
        assertEquals(List.of("Meaning word dropped: shall not exceed"),
                MeaningWords.check(ceiling, "Single counterparty exposure is 20% of capital.").problems());

        String floor = "The minimum holding period shall not be less than six months.";
        assertEquals(MeaningWords.Status.PASS, MeaningWords.check(floor, "Hold for at least six months.").status());
        assertEquals(MeaningWords.Status.FAIL, MeaningWords.check(floor, "Hold for six months.").status());
        assertEquals(MeaningWords.Status.FAIL, MeaningWords.check("Capital of not less than ₹10 crore.", "Keep capital of up to ₹10 crore.").status());
    }

    @Test
    void aConditionMustStayACondition() {
        String rbi = "The RE shall carry out the updation of KYC every two years. Provided that a customer whose KYC is up to date may "
                + "submit a self-declaration.";
        MeaningWords.Result r = MeaningWords.check(rbi, "Update KYC every two years. Customers with current KYC can just send a self-declaration.");
        assertEquals(List.of("Meaning word dropped: provided that"), r.problems());
        assertEquals(MeaningWords.Status.PASS, MeaningWords.check(rbi,
                "Update KYC every two years, but if a customer's KYC is current they can send a self-declaration.").status());
        assertTrue(r.found().containsAll(List.of("shall", "provided that", "may")));
        assertEquals(List.of("Meaning word dropped: unless"),
                MeaningWords.check("No account shall be opened unless the PAN is obtained.", "Get the PAN; open no account without it.").problems()
                        .stream().filter(p -> p.contains("unless")).toList());
        assertEquals(List.of("Meaning word dropped: only"),
                MeaningWords.check("Such loans shall be given only to salaried employees.", "Give such loans to salaried employees.").problems());
    }

    @Test
    void noSentenceCantBeChecked() {
        assertEquals(MeaningWords.Status.NO_SOURCE, MeaningWords.check(null, "Anything").status());
        assertNull(MeaningWords.check(" ", "x").passed());
        assertEquals(MeaningWords.Status.PASS, MeaningWords.check("Banks report frauds to RBI.", "Report frauds.").status(), "no meaning words");
    }
}
