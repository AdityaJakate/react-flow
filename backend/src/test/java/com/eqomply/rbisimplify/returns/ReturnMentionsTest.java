package com.eqomply.rbisimplify.returns;

import com.eqomply.rbisimplify.returns.ReturnFilers.Type;
import com.eqomply.rbisimplify.returns.ReturnMentions.MatchedOn;
import com.eqomply.rbisimplify.returns.ReturnMentions.Mention;
import com.eqomply.rbisimplify.returns.ReturnMentions.ReturnRef;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Returns as V44 stores them (name and code from RBI's list; filers read by ReturnFilers) and duty titles from the
 * register (real titles, document codes in brackets).
 */
class ReturnMentionsTest {
    static final ReturnRef DNBS10 = ref(1, "DNBS10", "DNBS10-Statutory Auditor Certificate (SAC) Return", "All NBFCs and ARCs");
    static final ReturnRef DNBS03 = ref(2, "DNBS03", "DNBS03-Important Prudential Parameters", "i. NBFC-UL (except CICs) ii. NBFC-ML [except CICs and Standalone Primary Dealers (SPDs)]");
    static final ReturnRef CRILC_MAIN = ref(3, null, "Central Repository of Information on Large Credits (CRILC) – Main", "All SCBs (excluding PBs and RRBs), LABs and AIFIs");
    static final ReturnRef CRILC_UCB = ref(4, null, "CRILC UCBs", "UCBs with total assets ₹500 crores and above as on 31st March of the previous financial year");
    static final ReturnRef FORM_A_SCB = ref(5, null, "Form-A (Sec.42, RBI Act, 1934)", "SCBs");
    static final ReturnRef FORM_A_NBFC = ref(6, null, "Form A Certificate", "All NBFCs");
    static final ReturnRef FORM_VIII = ref(7, null, "Form VIII (Sec. 24 of the BR Act, 1949)", "Commercial Banks");
    static final ReturnRef FMR4 = ref(8, "FMR-4", "FMR-4 Return on Robbery, Burglaries and Theft etc. (RBR)", "All Applicable NBFCs");
    static final ReturnRef DIVIDEND = ref(9, null, "Payment of dividend", "SCBs (excluding RRBs), SFBs, PBs, LABs");
    static final ReturnRef KCC = ref(10, null, "KCC", "All Scheduled Commerical Banks (including Small Finance Banks and excluding Regional Rural Banks)");
    static final ReturnRef PPI = ref(11, null, "PPI customer grievances", "SCBs (including RRBs), UCBs, StCBs, DCCBs, Payment Banks and Small Finance Banks and non-bank entities authorised to issue pre-paid payment instruments in India");
    static final ReturnRef RAQ = ref(12, "RAQ", "Return on Asset Quality (RAQ)", "Monthly [Section - 9 only by all SCBs except SFBs and PBs]/Quarterly [all CBs except PBs]");
    static final ReturnRef FRAUD = ref(13, "FMR", "Fraud Monitoring Return (FMR)", "All Applicable NBFCs");

    static final ReturnRef NOTE_REFUND = ref(14, null, "RBI note refund rules - statement of defective notes adjudicated at all chest branches", "All chest branches");
    static final ReturnRef FORM_FC = ref(15, null, "Form FC", "Person resident in India making ODI to submit to AD bank. The bank has to submit to RBI.");

    static final ReturnMentions MENTIONS = new ReturnMentions(List.of(DNBS10, DNBS03, CRILC_MAIN, CRILC_UCB, FORM_A_SCB,
            FORM_A_NBFC, FORM_VIII, FMR4, DIVIDEND, KCC, PPI, RAQ, FRAUD, NOTE_REFUND, FORM_FC));

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            [md-13585] Let the auditor file the DNBS10 certificate on CIMS              | NBFC | 1:code
            [md-13585] Middle layer and MFIs: auditor checks CRAR, DNBS03 and MFI status | NBFC | 2:code
            DNBS-03 and DNBS 10 are both due                                            | NBFC | 1:code 2:code
            [md-13145] Report large borrowers to CRILC monthly                         | SCB  | 3:code
            [md-13641] Report red flagged accounts of ₹3 crore or more on CRILC within seven days | SCB | 3:code
            Report large borrowers to CRILC every quarter                               | UCB  | 4:code
            [md-13160] Report CRR in Form A and SLR in Form VIII                       | SCB  | 5:code 7:code
            [md-13588] Inform RBI of each year's appointment in Form A                 | NBFC | 6:code
            Send the FMR-4 return on robberies to RBI each quarter                      | NBFC | 8:code
            Report frauds in the Fraud Monitoring Return within the time set           | NBFC | 13:name
            """)
    void findsTheReturnsADutyNames(String title, String documentType, String expected) {
        assertEquals(expected, show(MENTIONS.in(List.of(title.replaceFirst("^\\[[^]]+] ", "")), EnumSet.of(Type.valueOf(documentType)))));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            Keep the DNBS100 register up to date                                        | NBFC
            [md-13166] Shareholders must tell the bank of changes in their Form A details | SCB
            Seek approval before the payment of dividend                                | SCB
            Issue KCC to eligible farmers                                               | SCB
            Report PPI frauds to RBI                                                    | SCB
            Report CRILC data monthly                                                   | NBFC
            [ai-md-13056] Report the breach to RBI within a week                       | SCB
            [md-11200] File FC-GPR for pre-incorporation expense shares                | SCB
            """)
    void doesNotLinkWithoutAClearMention(String title, String documentType) {
        assertEquals("", show(MENTIONS.in(List.of(title.replaceFirst("^\\[[^]]+] ", "")), EnumSet.of(Type.valueOf(documentType)))));
    }

    @Test
    void aDutyWhoseDocumentTypeIsUnknownLinksToEveryReturnItNames() {
        assertEquals("3:code 4:code", show(MENTIONS.in(List.of("Report large borrowers to CRILC monthly"), Set.of())));
    }

    @Test
    void eachReturnIsLinkedOnceAcrossTitlePlainAndQuote() {
        List<Mention> found = MENTIONS.in(List.of("File DNBS10", "The auditor files DNBS10 on CIMS"), EnumSet.of(Type.NBFC));
        assertEquals(List.of(new Mention(1, MatchedOn.CODE)), found);
    }

    private static String show(List<Mention> ms) {
        return String.join(" ", ms.stream().map(m -> m.returnId() + ":" + m.on().dbValue()).toList());
    }

    private static ReturnRef ref(long id, String code, String name, String filer) {
        return new ReturnRef(id, code, name, ReturnFilers.entityTypes(filer));
    }
}
