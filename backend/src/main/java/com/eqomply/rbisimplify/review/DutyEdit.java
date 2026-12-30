package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.obligation.*;
import com.eqomply.rbisimplify.obligation.ObligationText.FieldChange;

import java.util.*;

/**
 * An editor's changes to a duty's fields: which differ from what is stored, and whether they change what the duty
 * means (a meaning word, a number or date, or the citation), which sends the edit to a second editor. Pure.
 */
public final class DutyEdit {
    private DutyEdit() {}

    static final int MAX_TITLE = 400;

    /**
     * The fields an editor may change; null leaves a field as it is. {@code dueText} "" clears the due wording;
     * {@code functions} without {@code dutyType} keeps the type. {@code bearer}: who must do it ({@link BearerRules}).
     */
    public record Changes(String title, String plain, String dueText, String para, String address, String dutyType,
                          List<String> functions, String bearer) {
        public static final Changes NONE = new Changes(null, null, null, null, null, null, null, null);

        /** Without the bearer. */
        public Changes(String title, String plain, String dueText, String para, String address, String dutyType, List<String> functions) {
            this(title, plain, dueText, para, address, dutyType, functions, null);
        }

        public boolean empty() {
            return title == null && plain == null && dueText == null && para == null && address == null && dutyType == null
                    && functions == null && bearer == null;
        }
    }

    /** What changing a field changes in meaning, in the words a second-check note uses. */
    public enum MeaningChange {
        NUMBER_OR_DATE("the edit changes a number or date"),
        MEANING_WORD("the edit changes a meaning word (must, may, not, at least, provided that and the like)"),
        CITATION("the edit changes the citation"),
        BEARER("the edit changes who must do it");

        public final String words;
        MeaningChange(String words) { this.words = words; }
    }

    /**
     * The fields whose new value differs from {@code o}'s, by {@link LockedFields} name, before and after.
     *
     * @throws IllegalArgumentException for a blank or too long title, too long address, an unknown duty type, function or
     *                                  bearer
     */
    public static Map<String, FieldChange> diff(Obligation o, Changes c) {
        Map<String, FieldChange> out = new LinkedHashMap<>();
        if (c.title() != null) {
            String t = c.title().strip();
            if (t.isEmpty()) throw new IllegalArgumentException("The title can't be empty.");
            if (t.length() > MAX_TITLE) throw new IllegalArgumentException("Keep the title under 400 characters.");
            put(out, LockedFields.TITLE, o.title, t);
        }
        if (c.plain() != null) put(out, LockedFields.PLAIN, o.plain, blankToNull(c.plain()));
        if (c.dueText() != null) put(out, LockedFields.DUE, blankToNull(o.dueText), blankToNull(c.dueText()));
        if (c.para() != null) {
            String p = c.para().strip();
            if (p.isEmpty()) throw new IllegalArgumentException("The citation can't be empty.");
            if (p.length() > 60) throw new IllegalArgumentException("Keep the citation under 60 characters.");
            put(out, LockedFields.PARA, o.para, p);
        }
        if (c.address() != null) {
            String a = blankToNull(c.address());
            if (a != null && a.length() > Obligation.ADDRESS_MAX) throw new IllegalArgumentException("Keep the address under 80 characters.");
            put(out, LockedFields.ADDRESS, o.address, a);
        }
        if (c.dutyType() != null || c.functions() != null) {
            DutyClassification before = o.classification();
            String type = c.dutyType() != null ? c.dutyType() : before == null ? null : before.type().dbValue();
            List<String> functions = c.functions() != null ? c.functions() : before == null ? List.of() : before.functionValues();
            DutyClassification next = DutyClassification.require(type, functions);
            String typeBefore = before == null ? null : before.type().dbValue();
            put(out, LockedFields.DUTY_TYPE, typeBefore, next.type().dbValue());
            put(out, LockedFields.FUNCTIONS, before == null ? "" : String.join(", ", before.functionValues()),
                    String.join(", ", next.functionValues()));
        }
        if (c.bearer() != null) {
            String b = BearerRules.known(c.bearer());
            if (b == null) throw new IllegalArgumentException("Who must do it is one of: " + String.join(", ", BearerRules.ALL) + ".");
            put(out, LockedFields.BEARER, o.bearer == null ? BearerRules.ENTITY : o.bearer, b);
        }
        return out;
    }

    /** What the changes alter in meaning, in a stable order; empty when they only reword. */
    public static List<MeaningChange> meaningChanges(Map<String, FieldChange> diff) {
        EnumSet<MeaningChange> out = EnumSet.noneOf(MeaningChange.class);
        if (diff.containsKey(LockedFields.PARA) || diff.containsKey(LockedFields.ADDRESS)) out.add(MeaningChange.CITATION);
        if (diff.containsKey(LockedFields.BEARER)) out.add(MeaningChange.BEARER);
        String before = text(diff, true), after = text(diff, false);
        if (!FactCheck.keys(before).equals(FactCheck.keys(after))) out.add(MeaningChange.NUMBER_OR_DATE);
        if (!MeaningWords.directions(before).equals(MeaningWords.directions(after))) out.add(MeaningChange.MEANING_WORD);
        return List.copyOf(out);
    }

    /** The title, plain line and due wording as they were (or will be), for the changed ones only. */
    private static String text(Map<String, FieldChange> diff, boolean before) {
        StringBuilder b = new StringBuilder();
        for (String f : List.of(LockedFields.TITLE, LockedFields.PLAIN, LockedFields.DUE)) {
            FieldChange c = diff.get(f);
            if (c == null) continue;
            String v = before ? c.old() : c.now();
            if (v != null) b.append(v).append(". ");
        }
        return b.toString();
    }

    private static void put(Map<String, FieldChange> out, String name, String before, String after) {
        if (!Objects.equals(before, after)) out.put(name, new FieldChange(before, after));
    }

    static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
