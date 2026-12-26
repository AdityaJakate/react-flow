package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Titles and explanations are real obligations from the register (production-like data, Dec 2026). */
class DutyClassifierTest {

    @ParameterizedTest(name = "{2}: {0}")
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            // prohibition
            "No oral or phone sanctions | null | prohibition",
            "Do not fund NBFC bill discounting | null | prohibition",
            "Don't tie compliance pay to business lines | null | prohibition",
            "Never sell an SNFA back to the borrower | null | prohibition",
            "Avoid window dressing of financials | null | prohibition",
            "Let customers leave free when charges change | Customers who do not accept a charge change can close their relationship within the 30 days at no cost. | process",
            "Use alert software for suspicious transactions | Run software that flags transactions that don't fit the customer's risk category. | process",
            "Keep CRR and SLR fully met to avoid the higher penal rates | null | process",
            "No pre-payment charges on small business floating loans | null | prohibition",
            "Keep no accounts for UNSC listed names | null | prohibition",
            "Bar finance for new ventures for five years | null | prohibition",
            "Do not use AIFs to get round bank rules | null | prohibition",
            "Keep outgoing calls until 60 days | Don't block outgoing calls on a financed device before the loan is 60 days past due. | prohibition",
            "Release no foreign exchange for Nepal and Bhutan | Foreign exchange cannot be released for travel to Nepal and Bhutan. | prohibition",
            // return
            "Report your Forex Correspondents every quarter | null | return",
            "Report frauds to RBI within 7 days | null | return",
            "Report regional office shifts within a month | null | return",
            "File the monthly Form TC statement | null | return",
            "Send RBI the IO's details within five working days | null | return",
            "Report the Liquidity Return on schedule | null | return",
            "Send the month-end full file by the 5th | Send the full file as on the last day of the month to the CICs by the 5th of the next month. | return",
            "Screen UNSC and UAPA lists daily and report matches | Hold the lists, check them every day, report matches to FIU-IND and MHA. | return",
            "Meet the standard filing timelines | Weekly returns are due by the following Wednesday, monthly within 15 days. | return",
            // disclosure
            "Put loan charges on the website | null | disclosure",
            "Publish the Code of Conduct | null | disclosure",
            "Disclose non-compliance in the annual report | null | disclosure",
            "Display limits and charges at ATMs | null | disclosure",
            "Disclose floating provisions in the notes | null | disclosure",
            "Publicise the BSBD account | null | disclosure",
            "Show rates and charges in promotions | Disclose the interest rate and other fees and charges in all promotional material. | disclosure",
            // board approval
            "Have a Board approved loan interest rate policy | null | board_approval",
            "Get Board approval for every new product | null | board_approval",
            "Have a Board-approved KYC policy | null | board_approval",
            "Set limits for unsecured consumer credit | Set Board approved limits for consumer credit sub-segments and monitor them. | board_approval",
            // policy
            "Adopt a recovery policy | null | policy",
            "Adopt an internal policy for third-party tie-ups | null | policy",
            "Get an external review of the Financing Framework | null | policy",
            "Adopt a recovery code of conduct | null | policy",
            "Manage risk on deals left out of margining | Have risk policies for deals where you choose not to exchange margin. | policy",
            "Report policy deviations to the Audit Committee | null | policy",
            // records
            "Keep records for at least five years | null | records",
            "Record reasons for rejecting a KYC application | null | records",
            "Preserve records under litigation | null | records",
            "Keep a register of systems holding customer data | null | records",
            "Keep an approved list of valuers | Have a procedure to empanel valuers and keep a register of approved valuers. | records",
            "Train sub-agents | Train sub-agents on operations and record keeping. | records",
            // process (nothing more specific)
            "Monitor transactions by risk across all channels | null | process",
            "Calculate FCNR(B) interest on a 360 day year | null | process",
            "Cap general provisions at 1.25% | null | process",
            "Rely on current CKYCR records without re-verifying | null | process",
            "Apply from October 1, 2026 | null | process",
            "Escalate adverse findings to the Board | null | process",
            "Reply no later than 30 days | null | process"
    })
    void dutyType(String title, String plain, String expected) {
        assertThat(DutyClassifier.classify(title, plain, null).type().dbValue()).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{1}: {0}")
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "Report policy deviations to the Audit Committee | acb",
            "Put shortlisted firms before the Audit Committee | acb",
            "Set up an ALCO headed by the CEO | alco",
            "Keep the Board informed on asset-liability management | board alco",
            "Appoint a Board-approved Compliance Officer | board",
            "Attend Board meetings | board",
            "Bring new staff on board quickly | null",
            "Name the Audit Committee of the Board in the policy | acb",
            "Follow the Securities and Exchange Board of India rules | null",
            "Review the IT Strategy Committee's minutes | itsc_ciso",
            "Have a data leak prevention strategy, with the CISO's sign-off | itsc_ciso",
            "Review information security incidents | itsc_ciso",
            "Make the CCO the contact point for RBI | cco",
            "Appoint a Chief Compliance Officer | cco",
            "Appoint a Principal Officer and tell FIU-IND and RBI | principal_officer",
            "Appoint grievance nodal officers | nodal_officer",
            "Publicise the Grievance Redressal Officer | nodal_officer",
            "Keep internal audit staff for three years | internal_audit",
            "Run concurrent audit of treasury | internal_audit",
            "Risk Management Committee oversees early warning | rmc",
            "No oral or phone sanctions | credit",
            "Transfer only stressed loans | credit",
            "Set limits for unsecured consumer credit | credit",
            "Credit the refund to the account within 10 working days | null",
            "Credit interest on savings deposits quarterly | null",
            "Check names against the UN sanctions list | null",
            "Accept KYC from another branch on transfer | ops",
            "Keep customer information secret | ops",
            "Round transactions to the nearest rupee | null"
    })
    void functions(String title, String expected) {
        List<String> want = expected == null ? List.of() : Arrays.asList(expected.split(" "));
        assertThat(DutyClassifier.classify(title, null, null).functionValues()).containsExactlyInAnyOrderElementsOf(want);
    }

    @Test
    void theTitleWinsOverThePlainExplanation() {
        assertThat(DutyClassifier.classify("Publish the policy on your website", "Do not hide it.", null).type())
                .isEqualTo(DutyType.DISCLOSURE);
    }

    @Test
    void aVerifiedQuoteIsReadLastAndOnlyWhenNothingElseMatches() {
        assertThat(DutyClassifier.classify("Handle it this way", "Plain words.", "The NBFC shall not lend against its own shares.").type())
                .isEqualTo(DutyType.PROHIBITION);
        assertThat(DutyClassifier.classify("Handle it this way", null, null).type()).isEqualTo(DutyType.PROCESS);
    }

    @Test
    void functionsComeFromTitleAndPlainButNotTheQuote() {
        assertThat(DutyClassifier.classify("Review limits", "The ALCO reviews them.", "The Audit Committee and the CCO ...").functionValues())
                .containsExactly("alco");
    }

    @Test
    void functionsAreInEnumOrderEachOnce() {
        assertThat(DutyClassifier.classify("Report loan frauds to the Audit Committee and the Board", "Loans and loans again.", null)
                .functionValues()).containsExactly("board", "acb", "credit");
    }

    @Test
    void theAiSortingIsKeptOnlyWhenEveryValueIsKnown() {
        DutyClassifier.Sorted ai = DutyClassifier.sortAiDuty("return", List.of("cco", "board"), "Anything", null, null);
        assertThat(ai.by()).isEqualTo(ClassifiedBy.AI);
        assertThat(ai.classification().type()).isEqualTo(DutyType.RETURN);
        assertThat(ai.classification().functionValues()).containsExactly("board", "cco");

        DutyClassifier.Sorted unknownType = DutyClassifier.sortAiDuty("High", List.of(), "Publish the Code of Conduct", null, null);
        assertThat(unknownType.by()).isEqualTo(ClassifiedBy.RULES);
        assertThat(unknownType.classification().type()).isEqualTo(DutyType.DISCLOSURE);

        DutyClassifier.Sorted unknownFunction = DutyClassifier.sortAiDuty("policy", List.of("treasury"), "Adopt a recovery policy", null, null);
        assertThat(unknownFunction.by()).isEqualTo(ClassifiedBy.RULES);

        assertThat(DutyClassifier.sortAiDuty(null, null, "Monitor SHG lending", null, null).classification().functionValues())
                .containsExactly("credit");
    }
}
