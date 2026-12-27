package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.common.DbValued;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * The reader-facing words for duty types, functions and frequencies, the same as the frontend's DUTY_TYPE_LABEL and
 * FUNCTION_LABEL (full names). Pure. Used where the server writes for people: exports and emails.
 */
public final class DutyLabels {
    private DutyLabels() {}

    private static final Map<DutyType, String> TYPE = new EnumMap<>(Map.of(
            DutyType.POLICY, "Policy", DutyType.RETURN, "Return", DutyType.DISCLOSURE, "Disclosure",
            DutyType.BOARD_APPROVAL, "Board approval", DutyType.PROCESS, "Process", DutyType.PROHIBITION, "Prohibition",
            DutyType.RECORDS, "Records"));

    private static final Map<DutyFunction, String> FUNCTION = new EnumMap<>(Map.ofEntries(
            Map.entry(DutyFunction.BOARD, "Board"), Map.entry(DutyFunction.ACB, "Audit Committee of the Board"),
            Map.entry(DutyFunction.RMC, "Risk Management Committee"), Map.entry(DutyFunction.ALCO, "Asset Liability Committee"),
            Map.entry(DutyFunction.ITSC_CISO, "IT Strategy Committee or CISO"), Map.entry(DutyFunction.CCO, "Chief Compliance Officer"),
            Map.entry(DutyFunction.PRINCIPAL_OFFICER, "Principal Officer"), Map.entry(DutyFunction.NODAL_OFFICER, "Nodal Officer"),
            Map.entry(DutyFunction.INTERNAL_AUDIT, "Internal audit"), Map.entry(DutyFunction.CREDIT, "Credit"),
            Map.entry(DutyFunction.OPS, "Operations")));

    private static final Map<DueFrequency, String> FREQUENCY = new EnumMap<>(Map.of(
            DueFrequency.DAILY, "Daily", DueFrequency.WEEKLY, "Weekly", DueFrequency.FORTNIGHTLY, "Fortnightly",
            DueFrequency.MONTHLY, "Monthly", DueFrequency.QUARTERLY, "Quarterly", DueFrequency.HALF_YEARLY, "Half-yearly",
            DueFrequency.ANNUAL, "Annual"));

    /** "Board approval" for "board_approval"; empty for null or an unknown value. */
    public static String dutyType(String dbValue) {
        return label(TYPE, DutyType.class, dbValue);
    }

    /** Full names, comma-separated, in the order given: "Audit Committee of the Board, Chief Compliance Officer". */
    public static String functions(List<String> dbValues) {
        if (dbValues == null) return "";
        return dbValues.stream().map(v -> label(FUNCTION, DutyFunction.class, v)).filter(s -> !s.isEmpty())
                .collect(Collectors.joining(", "));
    }

    /** "Half-yearly" for "half_yearly"; empty for null or an unknown value. */
    public static String frequency(String dbValue) {
        return label(FREQUENCY, DueFrequency.class, dbValue);
    }

    private static <E extends Enum<E> & DbValued> String label(Map<E, String> labels, Class<E> type, String dbValue) {
        if (dbValue == null) return "";
        for (E e : type.getEnumConstants()) if (e.dbValue().equals(dbValue)) return Objects.requireNonNull(labels.get(e));
        return "";
    }
}
