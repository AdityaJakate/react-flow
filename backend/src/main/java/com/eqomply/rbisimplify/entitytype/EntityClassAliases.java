package com.eqomply.rbisimplify.entitytype;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Older RBI names for classes of regulated entities (table entity_class_alias), such as NBFC-ND-SI or NBFC-D, read as
 * today's entity type and, where the old class fixes them, the Scale Based Regulation layers and the NBFC type. Used to
 * read who a document covers from RBI's text, and by the matcher on rules that still name an old class. Pure.
 */
public final class EntityClassAliases {
    /**
     * One old class. {@code layers}: the layers it is in (empty when that depends on size); {@code nbfcType}: the NBFC
     * type answer it means, or null; {@code alsoWritten}: other spellings RBI's text uses.
     */
    public record Alias(String oldName, String entityType, List<String> layers, String nbfcType, List<String> alsoWritten, String note) {
        public Alias {
            layers = layers == null ? List.of() : List.copyOf(layers);
            alsoWritten = alsoWritten == null ? List.of() : List.copyOf(alsoWritten);
        }

        /** The layers are fixed by the class, not by the entity's size. */
        public boolean layerKnown() { return !layers.isEmpty(); }
    }

    /** The old classes a sentence names, and what they say together. */
    public record Found(List<Alias> aliases, String entityType, List<String> layers, List<String> nbfcTypes) {
        public boolean isEmpty() { return aliases.isEmpty(); }

        /** "NBFC-ND-SI: depends on size ...; NBFC-D: Middle Layer or Upper Layer." */
        public String notes() {
            List<String> out = new ArrayList<>();
            for (Alias a : aliases) out.add(a.oldName() + ": " + a.note());
            return String.join(" ", out);
        }
    }

    public static final EntityClassAliases NONE = new EntityClassAliases(List.of());

    private final List<Alias> aliases;
    private final List<Map.Entry<Pattern, Alias>> patterns = new ArrayList<>();
    private final Map<String, Alias> byName = new HashMap<>();

    public EntityClassAliases(List<Alias> aliases) {
        this.aliases = List.copyOf(aliases);
        List<Map.Entry<String, Alias>> spellings = new ArrayList<>();
        for (Alias a : aliases) {
            byName.put(a.oldName().toLowerCase(Locale.ROOT), a);
            spellings.add(Map.entry(a.oldName(), a));
            for (String w : a.alsoWritten()) if (!w.isBlank()) spellings.add(Map.entry(w.strip(), a));
        }
        // Longest first, so "systemically important non-deposit taking NBFCs" is read before "non-deposit taking NBFCs".
        spellings.sort(Comparator.comparingInt((Map.Entry<String, Alias> e) -> e.getKey().length()).reversed());
        for (var e : spellings) patterns.add(Map.entry(pattern(e.getKey()), e.getValue()));
    }

    public List<Alias> all() { return aliases; }

    public boolean isEmpty() { return aliases.isEmpty(); }

    /** The alias of an old name as a rule or an answer writes it ("NBFC-ND-SI", "nbfc-d"), or empty. */
    public Optional<Alias> byName(String name) {
        return name == null ? Optional.empty() : Optional.ofNullable(byName.get(name.strip().toLowerCase(Locale.ROOT)));
    }

    /**
     * The old classes {@code text} names, each once, and what they say together: their layers when every one fixes its
     * layers (else none), and their NBFC types when every one names a type (else none).
     */
    public Found find(String text) {
        if (text == null || text.isBlank() || aliases.isEmpty()) return new Found(List.of(), null, List.of(), List.of());
        String rest = text;
        Set<Alias> found = new LinkedHashSet<>();
        for (var e : patterns) {
            Matcher m = e.getKey().matcher(rest);
            if (m.find()) {
                found.add(e.getValue());
                rest = m.replaceAll(" ");
            }
        }
        List<Alias> list = new ArrayList<>(found);
        Set<String> types = new LinkedHashSet<>();
        list.forEach(a -> types.add(a.entityType()));
        boolean allLayers = !list.isEmpty() && list.stream().allMatch(Alias::layerKnown);
        boolean allTypes = !list.isEmpty() && list.stream().allMatch(a -> a.nbfcType() != null);
        Set<String> layers = new LinkedHashSet<>();
        if (allLayers) list.forEach(a -> layers.addAll(a.layers()));
        Set<String> nbfcTypes = new LinkedHashSet<>();
        if (allTypes) list.forEach(a -> nbfcTypes.add(a.nbfcType()));
        return new Found(List.copyOf(list), types.size() == 1 ? types.iterator().next() : null, List.copyOf(layers), List.copyOf(nbfcTypes));
    }

    /**
     * {@code text} with every old class name taken out, so a caller can tell whether the text also names the entity
     * type in general ("all NBFCs") beside the old classes.
     */
    public String without(String text) {
        if (text == null) return null;
        String rest = text;
        for (var e : patterns) rest = e.getKey().matcher(rest).replaceAll(" ");
        return rest;
    }

    /**
     * A rule with old class names as values read as today's: an entityType value that is an old class becomes its entity
     * type; an nbfcType value becomes its NBFC type; a layer value becomes its layers when the class fixes them. Values
     * that are not old classes are kept. Returns the rule itself when nothing changes.
     */
    public JsonNode normalize(JsonNode rule) {
        if (rule == null || aliases.isEmpty()) return rule;
        JsonNode copy = rule.deepCopy();
        return walk(copy) ? copy : rule;
    }

    private boolean walk(JsonNode n) {
        boolean changed = false;
        if (n instanceof ObjectNode o) {
            String attr = o.path("attr").asText(null);
            if (attr != null) {
                for (String op : List.of("is", "in", "notIn", "has")) {
                    JsonNode v = o.get(op);
                    if (v == null) continue;
                    JsonNode replaced = replace(attr, v);
                    if (replaced != v) {
                        if (v.isTextual() && replaced.isArray() && replaced.size() != 1) { o.remove(op); o.set("in".equals(op) || "is".equals(op) ? "in" : op, replaced); }
                        else o.set(op, v.isTextual() && replaced.isArray() ? replaced.get(0) : replaced);
                        changed = true;
                    }
                }
            }
            for (Iterator<JsonNode> it = o.elements(); it.hasNext(); ) changed |= walk(it.next());
        } else if (n instanceof ArrayNode a) {
            for (JsonNode c : a) changed |= walk(c);
        }
        return changed;
    }

    /** The values read as today's; the same node when none is an old class. */
    private JsonNode replace(String attr, JsonNode v) {
        List<String> values = new ArrayList<>();
        if (v.isTextual()) values.add(v.asText());
        else if (v.isArray()) v.forEach(x -> values.add(x.asText()));
        else return v;
        boolean any = false;
        Set<String> out = new LinkedHashSet<>();
        for (String value : values) {
            Optional<Alias> a = byName(value);
            List<String> now = a.map(x -> switch (attr) {
                case "entityType" -> List.of(x.entityType());
                case "nbfcType" -> x.nbfcType() == null ? List.<String>of() : List.of(x.nbfcType());
                case "layer" -> x.layers();
                default -> List.<String>of();
            }).orElse(List.of());
            if (now.isEmpty()) out.add(value);
            else { out.addAll(now); any = true; }
        }
        if (!any) return v;
        ArrayNode arr = JsonNodeFactory.instance.arrayNode();
        out.forEach(arr::add);
        return arr;
    }

    /** "NBFC-ND-SI" matches "NBFC-ND-SI", "NBFCs-ND-SI" and "NBFC ND SI"; plain words match as words, plural or not. */
    static Pattern pattern(String spelling) {
        String[] parts = spelling.strip().split("[\\s-]+");
        StringBuilder b = new StringBuilder("(?<![\\p{L}\\p{N}-])");
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) b.append("[\\s\\-–]*");
            String part = parts[i];
            boolean last = i == parts.length - 1;
            // "deposit taking NBFCs" also matches "deposit taking NBFC".
            if (last && parts.length > 1 && part.length() > 2 && part.toLowerCase(Locale.ROOT).endsWith("s")) part = part.substring(0, part.length() - 1);
            b.append(Pattern.quote(part));
            // "NBFCs-D", "HFCs", "CICs": a plural s on the first word, on the last of several, or on a one-word name.
            if (i == 0 || last) b.append("s?");
        }
        b.append("(?![\\p{L}\\p{N}]|-[\\p{L}])");
        return Pattern.compile(b.toString(), Pattern.CASE_INSENSITIVE);
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(16)
    public static final class Description extends PartDescription {
        public Description() {
            super("entity-class-aliases", "Older names for classes of entities",
                    "Read RBI's pages (who a document covers), and the reader pages that match documents to a profile.",
                    List.of(
                            "A table (entity_class_alias) lists older RBI names such as NBFC-ND-SI, NBFC-ND, NBFC-D, NBFC-ICC, NBFC-MFI, NBFC-Factor, NBFC-IFC, HFC and CIC-ND-SI, each with today's entity type and, where the old class fixes them, the Scale Based Regulation layers and the NBFC type. A row is kept only for an entity type that exists here.",
                            "Plural and spaced spellings are read too (\"NBFCs-ND-SI\", \"NBFC ND SI\"), and other wordings RBI uses, such as \"deposit taking NBFCs\".",
                            "When the sentence saying who a document covers names only NBFCs, and only by old classes, the document's rule asks for the layers those classes are in (when every one of them fixes its layers) and the NBFC types they mean (when every one names a type). The reason quotes the sentence and says how each old class maps.",
                            "A rule that still names an old class as an entity type, NBFC type or layer is read as today's type, NBFC type or layers when a document is matched to a reader.",
                            "Setup questions show an old class with its present name, so a reader sees what a rule written with an old name asks of them."),
                    List.of(
                            "Where the layer depends on the entity's size (NBFC-ND-SI, NBFC-ND, NBFC-ICC, NBFC-MFI, NBFC-Factor), no layer is read: the rule covers every NBFC and the note says how the layer depends on size.",
                            "A sentence that names NBFCs in general as well as old classes (\"all NBFCs including NBFC-D\") is not narrowed.",
                            "Only names in the table are read. A class RBI describes in other words is not."));
        }
    }
}
