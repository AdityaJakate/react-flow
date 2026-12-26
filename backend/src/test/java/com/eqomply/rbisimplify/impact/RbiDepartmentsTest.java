package com.eqomply.rbisimplify.impact;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class RbiDepartmentsTest {
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "RBI/2026-27/330; DOR.CRE.REC.275/07-03-006/2026-27 | DOR  | Department of Regulation",
            "RBI/DoR/2026-27/131 · DOR.RAUG.AUT.REC.No.110/24.01.041/2026-27 | DOR | Department of Regulation",
            "RBI/2025-26/12 CO.DPSS.POLC.No.S-123/02.14.003/2025-26 | DPSS | Department of Payment and Settlement Systems",
            "RBI/2025-26/40 FIDD.CO.FSD.BC.No.5/05.02.001/2025-26 | FIDD | Financial Inclusion and Development Department",
            "RBI/2025-26/41 A.P. (DIR Series) Circular No. 3 FED | FED | Foreign Exchange Department",
            "RBI/2025-26/42 DoS.CO.PPG.SEC.No.4/11.01.005/2025-26 | DOS | Department of Supervision",
            "RBI/2025-26/43 DCM (CC) No.G-2/03.39.01/2025-26 | DCM | Department of Currency Management",
            "RBI/2025-26/44 DGBA.GBD.No.S-1/31.12.010/2025-26 | DGBA | Department of Government and Bank Accounts",
            "Dated 24 Jun 2026 (reference on RBI's page) | null | null",
            "Press release 2026-2027/1627 | null | null",
            "RBI/2026-27/252 | null | null"
    })
    void readsTheDepartmentCode(String refNo, String code, String name) {
        var d = RbiDepartments.fromRefNo(refNo);
        assertThat(d.map(RbiDepartments.Department::code).orElse(null)).isEqualTo(code);
        assertThat(d.map(RbiDepartments.Department::name).orElse(null)).isEqualTo(name);
    }

    @org.junit.jupiter.api.Test
    void noReferenceGivesNothing() {
        assertThat(RbiDepartments.fromRefNo(null)).isEmpty();
    }
}
