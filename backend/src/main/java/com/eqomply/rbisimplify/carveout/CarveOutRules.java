package com.eqomply.rbisimplify.carveout;

import com.eqomply.rbisimplify.entitytype.EntityClassAliases;
import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.eqomply.rbisimplify.obligation.ClauseSpans;
import com.eqomply.rbisimplify.obligation.ParagraphIndex;
import com.eqomply.rbisimplify.obligation.QuoteSpan;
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
 * Sentences of RBI's text that narrow who part of it covers: "This paragraph shall not apply to ...", "The provisions of
 * paragraph X shall apply only to ...", "Nothing in paragraph X shall apply to ...", "Notwithstanding ..., Upper Layer
 * NBFCs shall ...". Each is read into who it names (entity types, Scale Based Regulation layers, NBFC types, older class
 * names) and an applicability rule for them, with the paragraphs it governs and the clause it is in. Nothing here
 * changes who a duty covers: an editor confirms each first. Pure.
 */
public final class CarveOutRules {
    private CarveOutRules() {}

    public enum Kind {
        /** Covers only those named. */
        ONLY("only"),
        /** Covers everyone the document covers but those named. */
        EXCLUDES("excludes");
        public final String value;
        Kind(String value) { this.value = value; }
    }

    /** What part of the text the sentence governs. */
    public enum Scope {
        /** The paragraphs it names, or the one it is in ("This paragraph"). */
        PARAGRAPH,
        /** The clause it is in ("This clause", "This sub-paragraph"). */
        CLAUSE,
        /** The chapter it is in. */
        CHAPTER,
        /** Only the duty that sentence itself sets ("Notwithstanding ..., Upper Layer NBFCs shall ..."). */
        SENTENCE
    }

    /** Who a sentence names. {@code names}: as readers see them ("Upper Layer NBFCs", "Small finance bank"). */
    public record Named(List<String> entityTypes, List<String> layers, List<String> nbfcTypes, List<String> names) {
        public boolean isEmpty() { return entityTypes.isEmpty() && layers.isEmpty() && nbfcTypes.isEmpty(); }
    }

    /**
     * One narrowing sentence. {@code at}: the paragraph it is in; {@code start}/{@code end}: the sentence in that
     * paragraph's text; {@code clause}: the clause of that paragraph it is in, or null; {@code address}: where it is, as
     * readers see it; {@code targets}: the paragraphs it governs (for SCOPE PARAGRAPH and CHAPTER); {@code rule}: who it
     * covers as an applicability rule (for EXCLUDES the rule already says "not").
     */
    public record Found(Kind kind, Scope scope, ParagraphIndex.Para at, int start, int end, ClauseSpans.ClauseSpan clause,
                        String address, List<ParagraphIndex.Para> targets, Named named, JsonNode rule, String sentence) {
        public String sentenceSha() { return QuoteSpan.sha(sentence.replaceAll("\\s+", " ").strip()); }
    }

    /**
     * Who can be named: entity type codes with the spellings RBI uses for them, and the older class names. Build it with
     * {@link #of}, which adds RBI's usual spellings to the codes it is given.
     */
    public record Vocabulary(Map<String, String> typeNames, Map<String, List<String>> typeSpellings, EntityClassAliases aliases) {}

    private static final Map<String, List<String>> TYPE_SPELLINGS = Map.ofEntries(
            Map.entry("NBFC", List.of("non-banking financial companies", "non-banking financial company", "NBFCs", "NBFC")),
            Map.entry("SCB", List.of("scheduled commercial banks", "commercial banks", "SCBs")),
            Map.entry("SFB", List.of("small finance banks", "SFBs")),
            Map.entry("PB", List.of("payments banks")),
            Map.entry("UCB", List.of("primary (urban) co-operative banks", "urban co-operative banks", "primary co-operative banks", "UCBs")),
            Map.entry("RRB", List.of("regional rural banks", "RRBs")),
            Map.entry("ARC", List.of("asset reconstruction companies", "ARCs")),
            Map.entry("AIFI", List.of("all india financial institutions", "AIFIs")),
            Map.entry("LAB", List.of("local area banks", "LABs")),
            Map.entry("RCB", List.of("state co-operative banks", "district central co-operative banks", "central co-operative banks",
                    "rural co-operative banks", "StCBs", "DCCBs")),
            Map.entry("CRIC", List.of("credit information companies")),
            Map.entry("PA", List.of("payment aggregators")));

    private static final List<Map.Entry<String, List<String>>> LAYERS = List.of(
            Map.entry("Upper Layer", List.of("upper layer", "NBFC-ULs", "NBFC-UL")),
            Map.entry("Middle Layer", List.of("middle layer", "NBFC-MLs", "NBFC-ML")),
            Map.entry("Base Layer", List.of("base layer", "NBFC-BLs", "NBFC-BL")),
            Map.entry("Top Layer", List.of("top layer", "NBFC-TL")));

    private static final List<Map.Entry<String, List<String>>> NBFC_TYPES = List.of(
            Map.entry("HFC", List.of("housing finance companies", "housing finance company", "NBFC-HFCs", "HFCs")),
            Map.entry("CIC", List.of("core investment companies", "NBFC-CICs", "CICs")),
            Map.entry("MFI", List.of("microfinance institutions", "NBFC-MFIs", "NBFC-MFI")),
            Map.entry("IFC", List.of("infrastructure finance companies", "NBFC-IFCs")),
            Map.entry("ICC", List.of("investment and credit companies", "NBFC-ICCs")),
            Map.entry("Factor", List.of("NBFC-Factors", "NBFC-Factor")),
            Map.entry("P2P", List.of("peer to peer lending platforms", "NBFC-P2Ps", "NBFC-P2P")),
            Map.entry("AA", List.of("account aggregators", "NBFC-AAs", "NBFC-AA")),
            Map.entry("NOFHC", List.of("non-operative financial holding companies", "NOFHCs", "NOFHC")));

    private static final Map<String, String> NBFC_TYPE_NAMES = Map.of("HFC", "Housing finance companies", "CIC", "Core investment companies",
            "MFI", "NBFC-MFIs", "IFC", "Infrastructure finance companies", "ICC", "Investment and credit companies", "Factor", "NBFC-Factors",
            "P2P", "NBFC-P2P lending platforms", "AA", "Account aggregators", "NOFHC", "NOFHCs");

    /** The vocabulary for these entity types (code to name, as the entity_type table holds them) and older class names. */
    public static Vocabulary of(Map<String, String> typeNames, EntityClassAliases aliases) {
        Map<String, List<String>> spellings = new LinkedHashMap<>();
        for (var e : typeNames.entrySet()) {
            List<String> s = new ArrayList<>(TYPE_SPELLINGS.getOrDefault(e.getKey(), List.of()));
            if (e.getValue() != null) s.add(e.getValue().replaceAll("\\s*\\([^)]*\\)", "").strip());
            spellings.put(e.getKey(), s);
        }
        return new Vocabulary(Map.copyOf(typeNames), spellings, aliases == null ? EntityClassAliases.NONE : aliases);
    }

    private static final String PART = "(paragraph|para|sub-paragraph|clause|sub-clause|chapter|section)";
    private static final String LIST = "(\\d[0-9A-Za-z.()]*(?:\\s*(?:,|and|&|to)\\s*\\d[0-9A-Za-z.()]*)*)";
    private static final String APPLY = "shall\\s+(not\\s+)?(?:be\\s+)?appl(?:y|icable)\\s+(only\\s+)?to\\s+(.+)";
    /** "This paragraph shall not apply to ...", "The provisions of this chapter shall apply only to ...". */
    private static final Pattern SELF = Pattern.compile("(?i)\\b(?:th(?:is|ese)|the\\s+provisions\\s+of\\s+th(?:is|ese))\\s+"
            + PART + "s?\\s+" + APPLY);
    /** "The provisions of paragraph 5 shall not apply to ...", "Paragraphs 5 and 6 shall apply only to ...", "Nothing in paragraph 5 shall apply to ...". */
    private static final Pattern OTHER = Pattern.compile("(?i)\\b(nothing\\s+in\\s+|(?:the\\s+)?provisions\\s+of\\s+)?(?:paragraphs?|paras?)\\.?\\s+"
            + LIST + "(?:\\s+(?:above|below|of\\s+th(?:is|ese)\\s+\\w+))?\\s+" + APPLY);
    /** "Notwithstanding anything contained in ..., Upper Layer NBFCs shall ...". */
    private static final Pattern NOTWITHSTANDING = Pattern.compile("(?i)^notwithstanding\\b[^,]{0,300},\\s*(?:all\\s+|the\\s+|every\\s+)?(.{3,160}?)\\s+shall\\b");
    /** "... to NBFCs only": "only" at the end says the same as "only to". */
    private static final Pattern ONLY_AT_END = Pattern.compile("(?i)\\bonly\\s*[.;:]?\\s*$");
    private static final Pattern UNIT = Pattern.compile("(?<=[.;:])\\s+(?=[A-Z(\"\u201c])|\\n(?=\\s*\\()");

    /** Every narrowing sentence in the document's text, in text order. */
    public static List<Found> find(ParagraphIndex index, Vocabulary v) {
        List<Found> out = new ArrayList<>();
        for (ParagraphIndex.Para p : index.paragraphs()) {
            String body = p.body();
            if (body == null || body.isBlank()) continue;
            List<ClauseSpans.ClauseSpan> clauses = null;
            for (int[] u : units(body)) {
                String sentence = body.substring(u[0], u[1]);
                Found f = read(index, v, p, body, u[0], u[1], sentence);
                if (f == null) continue;
                if (clauses == null) clauses = ClauseSpans.of(body);
                ClauseSpans.ClauseSpan clause = ClauseSpans.innermost(clauses, u[0], u[1]);
                String address = index.address(p, clause == null ? "" : ClauseSpans.suffix(clause.label()));
                out.add(new Found(f.kind(), f.scope(), p, u[0], u[1], clause, address, f.targets(), f.named(), f.rule(), sentence.strip()));
            }
        }
        return out;
    }

    /** The paragraph's sentences (offsets), split at full stops, semicolons and colons before a capital, and before a clause's line. */
    static List<int[]> units(String body) {
        List<int[]> out = new ArrayList<>();
        Matcher m = UNIT.matcher(body);
        int from = 0;
        while (m.find()) {
            add(out, body, from, m.start());
            from = m.end();
        }
        add(out, body, from, body.length());
        return out;
    }

    private static void add(List<int[]> out, String body, int from, int to) {
        while (from < to && Character.isWhitespace(body.charAt(from))) from++;
        while (to > from && Character.isWhitespace(body.charAt(to - 1))) to--;
        if (to > from) out.add(new int[]{from, to});
    }

    private static Found read(ParagraphIndex index, Vocabulary v, ParagraphIndex.Para p, String body, int start, int end, String sentence) {
        Matcher self = SELF.matcher(sentence);
        if (self.find()) {
            String part = self.group(1).toLowerCase(Locale.ROOT);
            Kind kind = kind(self.group(2) != null, self.group(3) != null || ONLY_AT_END.matcher(self.group(4)).find());
            if (kind == null) return null;
            Scope scope = part.equals("chapter") || part.equals("section") ? Scope.CHAPTER
                    : part.equals("paragraph") || part.equals("para") ? Scope.PARAGRAPH : Scope.CLAUSE;
            List<ParagraphIndex.Para> targets = scope == Scope.CHAPTER ? chapterOf(index, p) : List.of(p);
            return found(kind, scope, p, targets, self.group(4), v, sentence);
        }
        Matcher other = OTHER.matcher(sentence);
        if (other.find()) {
            boolean nothing = other.group(1) != null && other.group(1).toLowerCase(Locale.ROOT).startsWith("nothing");
            boolean not = other.group(3) != null;
            boolean only = other.group(4) != null || ONLY_AT_END.matcher(other.group(5)).find();
            Kind kind = nothing ? (not || only ? null : Kind.EXCLUDES) : kind(not, only);
            if (kind == null) return null;
            List<ParagraphIndex.Para> targets = new ArrayList<>();
            for (String label : other.group(2).split("\\s*(?:,|and|&)\\s*")) {
                if (label.contains("to")) continue; // a range is not read
                for (ParagraphIndex.Resolution r : index.resolveAll(label.strip()))
                    if (r.status() == ParagraphIndex.Status.FOUND) for (ParagraphIndex.Para t : r.paragraphs()) if (!targets.contains(t)) targets.add(t);
            }
            if (targets.isEmpty()) return null;
            return found(kind, Scope.PARAGRAPH, p, targets, other.group(5), v, sentence);
        }
        Matcher nw = NOTWITHSTANDING.matcher(sentence.strip());
        if (nw.find()) return found(Kind.ONLY, Scope.SENTENCE, p, List.of(p), nw.group(1), v, sentence);
        return null;
    }

    /** "shall not apply to": excludes; "shall apply only to": only; "shall apply to" alone narrows nothing. */
    private static Kind kind(boolean not, boolean only) {
        if (not && only) return null;
        if (not) return Kind.EXCLUDES;
        return only ? Kind.ONLY : null;
    }

    private static Found found(Kind kind, Scope scope, ParagraphIndex.Para p, List<ParagraphIndex.Para> targets, String words, Vocabulary v, String sentence) {
        Named named = named(words, v);
        if (named == null || named.isEmpty()) return null;
        return new Found(kind, scope, p, 0, 0, null, null, List.copyOf(targets), named, rule(kind, named), sentence);
    }

    private static List<ParagraphIndex.Para> chapterOf(ParagraphIndex index, ParagraphIndex.Para p) {
        List<ParagraphIndex.Para> out = new ArrayList<>();
        for (ParagraphIndex.Para x : index.paragraphs())
            if (Objects.equals(x.chapterCode(), p.chapterCode()) && Objects.equals(x.chapterName(), p.chapterName())) out.add(x);
        return out;
    }

    /**
     * Who {@code words} name; null when they name an older class whose layer depends on the entity's size (the rule
     * can't say it), empty when they name nobody we know. "NBFCs" beside a layer or an NBFC type only says they are
     * NBFCs, so it is not read as all NBFCs.
     */
    static Named named(String words, Vocabulary v) {
        if (words == null) return null;
        String rest = " " + words.replace('\u00a0', ' ') + " ";
        List<String> names = new ArrayList<>();
        Set<String> layers = new LinkedHashSet<>(), nbfcTypes = new LinkedHashSet<>(), types = new LinkedHashSet<>();

        EntityClassAliases.Found old = v.aliases().find(rest);
        if (!old.isEmpty()) {
            for (EntityClassAliases.Alias a : old.aliases()) {
                if (!a.layerKnown() && a.nbfcType() == null) return null;
                names.add(a.oldName());
                if (a.layerKnown()) layers.addAll(a.layers());
                if (a.nbfcType() != null) nbfcTypes.add(a.nbfcType());
                if (a.entityType() != null) types.add(a.entityType());
            }
            rest = v.aliases().without(rest);
        }
        for (var e : LAYERS) {
            String found = take(e.getValue(), rest);
            if (found == null) continue;
            layers.add(e.getKey());
            names.add(e.getKey() + " NBFCs");
            rest = remove(rest, e.getValue());
        }
        for (var e : NBFC_TYPES) {
            String found = take(e.getValue(), rest);
            if (found == null) continue;
            nbfcTypes.add(e.getKey());
            names.add(NBFC_TYPE_NAMES.getOrDefault(e.getKey(), e.getKey()));
            rest = remove(rest, e.getValue());
        }
        // Entity types in the order the sentence names them.
        TreeMap<Integer, String> typeAt = new TreeMap<>();
        for (var e : v.typeSpellings().entrySet()) {
            int at = first(e.getValue(), rest);
            if (at < 0) continue;
            rest = remove(rest, e.getValue());
            if ("NBFC".equals(e.getKey()) && (!layers.isEmpty() || !nbfcTypes.isEmpty())) continue;
            typeAt.put(at, e.getKey());
        }
        for (String code : typeAt.values()) {
            types.add(code);
            String n = v.typeNames().get(code);
            names.add(n == null ? code : n.replaceAll("\\s*\\([^)]*\\)", "").strip());
        }
        if (!layers.isEmpty() || !nbfcTypes.isEmpty()) types.remove("NBFC");
        return new Named(List.copyOf(types), List.copyOf(layers), List.copyOf(nbfcTypes), List.copyOf(new LinkedHashSet<>(names)));
    }

    /** Where the first of the spellings is in the text; -1 for none. */
    private static int first(List<String> spellings, String text) {
        int best = -1;
        for (String s : spellings) {
            Matcher m = word(s).matcher(text);
            if (m.find() && (best < 0 || m.start() < best)) best = m.start();
        }
        return best;
    }

    private static String take(List<String> spellings, String text) {
        for (String s : spellings) if (word(s).matcher(text).find()) return s;
        return null;
    }

    private static String remove(String text, List<String> spellings) {
        String out = text;
        for (String s : spellings) out = word(s).matcher(out).replaceAll(" ");
        return out;
    }

    private static Pattern word(String spelling) {
        String q = Pattern.quote(spelling).replace(" ", "\\E\\s+\\Q");
        boolean caps = spelling.chars().filter(Character::isUpperCase).count() >= 2;
        return Pattern.compile("(?<![A-Za-z0-9-])" + q + "(?![A-Za-z0-9-])", caps ? 0 : Pattern.CASE_INSENSITIVE);
    }

    /** Who the sentence covers as a rule: those named (any of them), or for EXCLUDES everyone but them. */
    static JsonNode rule(Kind kind, Named n) {
        JsonNodeFactory f = JsonNodeFactory.instance;
        List<JsonNode> parts = new ArrayList<>();
        if (!n.entityTypes().isEmpty()) parts.add(in(f, "entityType", n.entityTypes()));
        if (!n.layers().isEmpty()) parts.add(in(f, "layer", n.layers()));
        if (!n.nbfcTypes().isEmpty()) parts.add(in(f, "nbfcType", n.nbfcTypes()));
        JsonNode group;
        if (parts.size() == 1) group = parts.get(0);
        else {
            ObjectNode any = f.objectNode();
            ArrayNode a = any.putArray("any");
            parts.forEach(a::add);
            group = any;
        }
        if (kind == Kind.ONLY) return group;
        ObjectNode not = f.objectNode();
        not.set("not", group);
        return not;
    }

    private static ObjectNode in(JsonNodeFactory f, String attr, List<String> values) {
        ObjectNode o = f.objectNode().put("attr", attr);
        ArrayNode a = o.putArray("in");
        values.forEach(a::add);
        return o;
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(54)
    public static final class Description extends PartDescription {
        public Description() {
            super("carve-outs", "Who one duty covers: RBI's own carve-outs",
                    "After each AI reading, when RBI's text changes, and the daily read-defined-terms job; the review screen confirms them.",
                    List.of(
                            "A sentence narrows who part of the text covers when it says \"This paragraph (clause, chapter) shall not apply to ...\", \"... shall apply only to ...\", \"The provisions of paragraph X shall not apply to ...\", \"Nothing in paragraph X shall apply to ...\", or starts \"Notwithstanding ...,\" and names who \"shall\" do something.",
                            "Who it names is read as entity types (\"small finance banks\", \"UCBs\"), Scale Based Regulation layers (\"Upper Layer\", \"NBFC-UL\"), NBFC types (\"HFCs\", \"NBFC-MFIs\", \"Core Investment Companies\") and older class names (\"NBFC-D\"). \"NBFCs\" beside a layer or an NBFC type only says they are NBFCs. An older class whose layer depends on the entity's size can't be put as a rule, so that sentence is not read.",
                            "\"This paragraph\" governs the duties of its own paragraph; \"this clause\" those whose sentence is in that clause; \"this chapter\" those of its chapter; \"paragraph X\" those citing X; a \"Notwithstanding\" sentence only the duty that sentence sets.",
                            "\"Shall apply only to\" (or \"... to X only\") covers only those named; \"shall not apply to\" covers everyone the document covers but those named. Several named are any of them.",
                            "Nothing changes who a duty covers until an editor confirms the carve-out on the review screen; until then readers see \"Who it covers may be narrower: see para X\". Confirming adds the carve-out to the duty's rule (its rule is then \"carve_out\"), turning it down keeps the duty as it was; either is a row in the duty's history.",
                            "When the sentence changes or goes, its carve-out is proposed again; one an editor confirmed stops narrowing the duty until an editor confirms it again. A carve-out that stops narrowing, or that an editor turns down after confirming it, gives the duty back the rule it had before: an editor's own rule stays the editor's."),
                    List.of(
                            "A range such as \"paragraphs 5 to 7\" is not read.",
                            "Several groups named together are read as any of them, though RBI may mean both (\"Upper Layer HFCs\"); the editor checks the names before confirming.",
                            "A carve-out written in other words (\"except ...\", \"other than ...\") is not read."));
        }
    }
}
