package com.eqomply.rbisimplify.returns;

import com.eqomply.rbisimplify.returns.ReturnFilers.Type;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Filer wording copied from RBI's list of returns (BS_Listofallreturns.aspx, read 26 Dec 2026); row numbers in brackets. */
class ReturnFilersTest {

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            [5] SCBs (including RRBs), UCBs, StCBs, DCCBs, Payment Banks and Small Finance Banks | SCB SFB PB UCB RRB RCB
            [91] All SCBs (excluding RRBs and Payment Banks) and LABs                             | SCB SFB LAB
            [94] All SCBs [excluding SFBs and PBs]                                                | SCB RRB
            [104] All SCBs (excluding PBs and RRBs), LABs and AIFIs                               | SCB SFB AIFI LAB
            [10] Quarterly-SCBs (excluding RRBs), Annual-SCBs (including RRBs)                    | SCB SFB PB RRB
            [35] All Scheduled Commerical Banks (including Small Finance Banks and excluding Regional Rural Banks) | SCB SFB PB
            [136] Commercial Banks (other than Small Finance Banks, Payment Banks, and Local Area Banks) Small Finance Banks Payments Banks Local Area Banks Regional Rural Banks Urban Co-operative Banks Rural Co-operative Banks | SCB SFB PB UCB RRB LAB RCB
            [127] All SCBs (excluding FBs), AIFIs, Scheduled UCBs, Non Scheduled PBs              | SCB SFB PB UCB RRB AIFI
            [37] Public Sector Banks, Private Sector Banks and Foreign Banks                      | SCB
            [164] i. NBFC - Upper Layer (NBFC-UL), [except Core Investment Companies (CICs)] ii. NBFC - Middle Layer (NBFC-ML) (except CICs) | NBFC
            [172] All NBFCs and ARCs                                                              | NBFC ARC
            [169] ARCs                                                                            | ARC
            [2] SIDBI, NABARD, NHB, EXIM BANK, NABFID                                              | AIFI
            [140] UCBs with total assets ₹500 crores and above as on 31st March of the previous financial year | UCB
            [64] StCBs, DCCBs                                                                     | RCB
            [219] Non-bank Payment Aggregator (PA)                                                | PA
            [226.6] All Credit Information Companies                                             | CRIC
            [26] AD Category - I Banks                                                            | SCB SFB PB UCB RRB LAB RCB
            [84] Authorised Dealer Category-I Banks and Standalone Primary Dealers authorised as Authorised Dealer Category-III | NBFC SCB SFB PB UCB RRB LAB RCB
            [12] Banks which are engaged in international transactions                            | SCB SFB PB UCB RRB LAB RCB
            [59] Local Area Banks                                                                 | LAB
            [227] All regulated entities under the purview on the Internal Ombudsman Directions   | NBFC SCB SFB PB UCB RRB ARC AIFI PA LAB RCB CRIC
            """)
    void readsWhoFilesInRbisWords(String filer, String types) {
        assertEquals(set(types), ReturnFilers.entityTypes(filer.replaceFirst("^\\[[0-9.]+] ", "")));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            [28] FFMCs/non-bank ADs Category-II
            [19] All India resident companies which have outstanding FDI and/ or ODI in their balance sheet as the end of the latest financial year.
            [149] LLP
            [200] Depositories
            [191] Debenture Trustees
            """)
    void wordingThatNamesNoRegulatedEntityGivesNoType(String filer) {
        assertEquals(Set.of(), ReturnFilers.entityTypes(filer.replaceFirst("^\\[[0-9.]+] ", "")));
    }

    private static Set<Type> set(String names) {
        Set<Type> out = EnumSet.noneOf(Type.class);
        Arrays.stream(names.trim().split("\\s+")).map(Type::valueOf).forEach(out::add);
        return out;
    }
}
