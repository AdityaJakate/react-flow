package com.eqomply.rbisimplify.impact;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The RBI department that issued a document, read from the department code in its reference number, such as
 * "RBI/2026-27/330; DOR.CRE.REC.275/07-03-006/2026-27" (DOR) or "CO.DPSS.POLC.No.S-123" (DPSS). Codes are read
 * case-insensitively ("DoR"). The first known code wins; a reference with none gives nothing.
 */
public final class RbiDepartments {
    private RbiDepartments() {}

    public record Department(String code, String name) {}

    private static final Pattern WORD = Pattern.compile("[A-Za-z]+");

    private static final Map<String, String> NAMES = Map.ofEntries(
            Map.entry("DOR", "Department of Regulation"),
            Map.entry("DOS", "Department of Supervision"),
            Map.entry("FIDD", "Financial Inclusion and Development Department"),
            Map.entry("DPSS", "Department of Payment and Settlement Systems"),
            Map.entry("FED", "Foreign Exchange Department"),
            Map.entry("DCM", "Department of Currency Management"),
            Map.entry("DGBA", "Department of Government and Bank Accounts"),
            Map.entry("CEPD", "Consumer Education and Protection Department"),
            Map.entry("FMRD", "Financial Markets Regulation Department"),
            Map.entry("FMOD", "Financial Markets Operations Department"),
            Map.entry("IDMD", "Internal Debt Management Department"),
            Map.entry("EFD", "Enforcement Department"),
            Map.entry("DEPR", "Department of Economic and Policy Research"),
            Map.entry("DSIM", "Department of Statistics and Information Management"),
            Map.entry("DIT", "Department of Information Technology"),
            Map.entry("DBR", "Department of Banking Regulation"),
            Map.entry("DBS", "Department of Banking Supervision"),
            Map.entry("DBOD", "Department of Banking Operations and Development"),
            Map.entry("DNBR", "Department of Non-Banking Regulation"),
            Map.entry("DNBS", "Department of Non-Banking Supervision"),
            Map.entry("DCBR", "Department of Co-operative Bank Regulation"),
            Map.entry("DCBS", "Department of Co-operative Bank Supervision"),
            Map.entry("UBD", "Urban Banks Department"),
            Map.entry("RPCD", "Rural Planning and Credit Department"),
            Map.entry("DEIO", "Department of External Investments and Operations"));

    public static Optional<Department> fromRefNo(String refNo) {
        if (refNo == null) return Optional.empty();
        Matcher m = WORD.matcher(refNo);
        while (m.find()) {
            String code = m.group().toUpperCase(Locale.ROOT);
            String name = NAMES.get(code);
            if (name != null) return Optional.of(new Department(code, name));
        }
        return Optional.empty();
    }
}
