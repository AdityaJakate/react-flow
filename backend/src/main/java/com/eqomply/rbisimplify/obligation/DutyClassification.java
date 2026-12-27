package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.common.DbValued;

import java.util.*;
import java.util.stream.Collectors;

/**
 * An obligation's duty type and the functions that carry it out. Functions are kept once each, in
 * {@link DutyFunction} order, so the same set always reads and compares the same.
 */
public record DutyClassification(DutyType type, List<DutyFunction> functions) {
    public DutyClassification {
        Objects.requireNonNull(type, "type");
        functions = normalise(functions);
    }

    /** The functions under their database spellings, as stored and sent by the API. */
    public List<String> functionValues() {
        return functions.stream().map(DutyFunction::dbValue).toList();
    }

    /** From database spellings, when every value is known: what the AI's answer must meet to be kept. */
    public static Optional<DutyClassification> parse(String type, Collection<String> functions) {
        DutyType t = find(DutyType.class, type);
        if (t == null) return Optional.empty();
        List<DutyFunction> fs = new ArrayList<>();
        for (String f : Optional.ofNullable(functions).orElse(List.of())) {
            DutyFunction fn = find(DutyFunction.class, f);
            if (fn == null) return Optional.empty();
            fs.add(fn);
        }
        return Optional.of(new DutyClassification(t, fs));
    }

    /**
     * From database spellings, as an editor sends them.
     * @throws IllegalArgumentException naming the value that is not known, and the values that are
     */
    public static DutyClassification require(String type, Collection<String> functions) {
        DutyType t = find(DutyType.class, type);
        if (t == null) throw new IllegalArgumentException("Duty type must be one of: " + values(DutyType.values()) + ".");
        List<DutyFunction> fs = new ArrayList<>();
        for (String f : Optional.ofNullable(functions).orElse(List.of())) {
            DutyFunction fn = find(DutyFunction.class, f);
            if (fn == null) throw new IllegalArgumentException("Unknown function: " + f + ". Use one of: " + values(DutyFunction.values()) + ".");
            fs.add(fn);
        }
        return new DutyClassification(t, fs);
    }

    /**
     * What a reader sees change between two classifications, as register change fields: "dutyType" and "functions"
     * ("acb, cco"). {@code before} may be null (not sorted yet).
     */
    public static Map<String, ObligationText.FieldChange> changes(DutyClassification before, DutyClassification after) {
        Map<String, ObligationText.FieldChange> out = new LinkedHashMap<>();
        String oldType = before == null ? null : before.type().dbValue();
        String oldFunctions = before == null ? null : String.join(", ", before.functionValues());
        String newFunctions = String.join(", ", after.functionValues());
        if (!Objects.equals(oldType, after.type().dbValue())) out.put("dutyType", new ObligationText.FieldChange(oldType, after.type().dbValue()));
        if (!Objects.equals(oldFunctions, newFunctions)) out.put("functions", new ObligationText.FieldChange(oldFunctions, newFunctions));
        return out;
    }

    private static <E extends Enum<E> & DbValued> E find(Class<E> type, String value) {
        if (value == null) return null;
        String v = value.strip();
        for (E e : type.getEnumConstants()) if (e.dbValue().equals(v)) return e;
        return null;
    }

    private static String values(DbValued[] all) {
        return Arrays.stream(all).map(DbValued::dbValue).collect(Collectors.joining(", "));
    }

    private static List<DutyFunction> normalise(Collection<DutyFunction> functions) {
        if (functions == null || functions.isEmpty()) return List.of();
        EnumSet<DutyFunction> set = EnumSet.noneOf(DutyFunction.class);
        set.addAll(functions);
        return List.copyOf(set);
    }
}
