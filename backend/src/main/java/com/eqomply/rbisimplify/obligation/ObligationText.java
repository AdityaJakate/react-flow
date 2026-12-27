package com.eqomply.rbisimplify.obligation;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** The fields of an obligation a reader sees change between two readings of its document. Pure. */
public record ObligationText(String title, String plain, String quote, String para, String dueText) {

    /** A field's value before and after. */
    public record FieldChange(String old, String now) {}

    public static ObligationText of(Obligation o) {
        return new ObligationText(o.title, o.plain, o.quote, o.para, o.dueText);
    }

    /** The fields whose value differs, by name, in a stable order. */
    public Map<String, FieldChange> changesTo(ObligationText next) {
        Map<String, FieldChange> out = new LinkedHashMap<>();
        put(out, "title", title, next.title);
        put(out, "plain", plain, next.plain);
        put(out, "quote", quote, next.quote);
        put(out, "para", para, next.para);
        put(out, "due", dueText, next.dueText);
        return out;
    }

    private static void put(Map<String, FieldChange> out, String name, String a, String b) {
        if (!Objects.equals(a, b)) out.put(name, new FieldChange(a, b));
    }
}
