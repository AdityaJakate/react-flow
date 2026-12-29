package com.eqomply.rbisimplify.ingest.rbi;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Picks facts out of a parsed RBI page without rewriting them: who it covers, when it starts, and its chapters.
 * The summary lines it returns quote RBI's sentences; the only words added are short labels such as "Who it covers".
 */
public final class RbiTextFacts {

    private RbiTextFacts() {}

    /**
     * The entity types a cover sentence names. When it names NBFCs only by older classes ({@code classes}), the
     * Scale Based Regulation {@code layers} and {@code nbfcTypes} those classes fix; empty when they don't.
     */
    public record CoverTypes(Set<String> types, String evidence, List<String> layers, List<String> nbfcTypes,
                             com.eqomply.rbisimplify.entitytype.EntityClassAliases.Found classes) {
        public CoverTypes(Set<String> types, String evidence) { this(types, evidence, List.of(), List.of(), null); }
    }

    static final Pattern SENTENCE_END = Pattern.compile("(?<=[.;:])\\s+(?=[A-Z(])");

    /** The summary lines for a page, each one RBI's own wording. */
    public static List<String> summary(RbiPageParser.Page page) {
        List<String> out = new ArrayList<>();
        String cover = coverSentence(page);
        if (cover != null) out.add("Who it covers: " + cover);
        String start = startSentence(page);
        if (start != null) out.add("When it starts: " + start);
        List<String> names = new ArrayList<>();
        for (RbiPageParser.Chapter c : page.chapters()) {
            if (!c.name().equals("Text") && !c.name().equals("Opening text")) names.add(c.name());
        }
        if (names.size() > 1) {
            out.add("What it covers: " + String.join("; ", names) + ".");
        } else {
            for (String s : operative(page)) out.add(s);
        }
        return out;
    }

    /** The first sentence that says who the text applies to, or the addressee line. */
    public static String coverSentence(RbiPageParser.Page page) {
        for (RbiPageParser.Para p : paras(page)) {
            String h = p.heading() == null ? "" : p.heading().toLowerCase(Locale.ROOT);
            String b = p.body();
            if (h.contains("applicab") || b.matches("(?s).*\\b(shall|will) (be )?appl(y|icable) to\\b.*")) {
                String s = sentenceWith(b, "appl");
                if (s != null) return trim(s, 400);
            }
        }
        if (page.addressee() != null) return trim(page.addressee().replace("\n", "; "), 400);
        return null;
    }

    /** The first sentence that says when the text takes effect. */
    public static String startSentence(RbiPageParser.Page page) {
        for (RbiPageParser.Para p : paras(page)) {
            String s = sentenceWith(p.body(), "come into effect", "come into force", "effective from", "with immediate effect", "take effect");
            if (s != null) return trim(s, 300);
        }
        return null;
    }

    /** For short texts with no chapters: the opening sentence and the paragraphs that make the change. */
    static List<String> operative(RbiPageParser.Page page) {
        List<String> out = new ArrayList<>();
        List<RbiPageParser.Para> ps = paras(page);
        if (ps.isEmpty()) return out;
        String first = firstSentence(ps.get(0).body());
        if (first != null && !first.toLowerCase(Locale.ROOT).startsWith("in exercise of the powers")) out.add(trim(first, 300));
        for (RbiPageParser.Para p : ps) {
            String b = p.body();
            String l = b.toLowerCase(Locale.ROOT);
            if (l.contains("stands deleted") || l.contains("shall be substituted") || l.contains("shall be inserted")
                    || l.contains("is substituted") || l.contains("is inserted") || l.contains("shall be replaced")
                    || l.contains("stands withdrawn") || l.contains("are advised") || l.contains("is advised")) {
                String s = trim(firstSentence(b), 300);
                if (s != null && !out.contains(s)) out.add((p.no().isEmpty() ? "" : "Para " + p.no() + ": ") + s);
            }
            if (out.size() >= 4) break;
        }
        return out;
    }

    // Order matters: longer names first, so that "Urban Co-operative Banks" is not also read as "Commercial Banks".
    private static final Map<String, Pattern> TYPES = new LinkedHashMap<>();
    static {
        TYPES.put("UCB", Pattern.compile("\\b(urban co-?operative banks?|primary \\(urban\\) co-?operative banks?|primary co-?operative banks?|ucbs?)\\b"));
        TYPES.put("RCB", Pattern.compile("\\b(state co-?operative banks?|central co-?operative banks?|rural co-?operative banks?|stcbs?|dccbs?)\\b"));
        TYPES.put("RRB", Pattern.compile("\\b(regional rural banks?|rrbs?)\\b"));
        TYPES.put("SFB", Pattern.compile("\\b(small finance banks?|sfbs?)\\b"));
        TYPES.put("PB", Pattern.compile("\\b(payments banks?)\\b"));
        TYPES.put("LAB", Pattern.compile("\\b(local area banks?|labs)\\b"));
        TYPES.put("AIFI", Pattern.compile("\\b(all india financial institutions?|aifis?)\\b"));
        TYPES.put("NBFC", Pattern.compile("\\b(non-banking financial compan(y|ies)|nbfcs?|housing finance compan(y|ies)|hfcs)\\b"));
        TYPES.put("ARC", Pattern.compile("\\b(asset reconstruction compan(y|ies)|arcs)\\b"));
        TYPES.put("CRIC", Pattern.compile("\\b(credit information compan(y|ies)|cics)\\b"));
        TYPES.put("PA", Pattern.compile("\\b(payment aggregators?|payment system operators?)\\b"));
        TYPES.put("SCB", Pattern.compile("\\b(commercial banks?|banking compan(y|ies)|scheduled banks)\\b"));
    }

    /**
     * Entity types that the cover sentence names, after dropping text in brackets and "other than / excluding" phrases,
     * which name the types that are left out. Returns null when it names none, so a caller keeps what it had.
     */
    public static CoverTypes coverTypes(String sentence) {
        return coverTypes(sentence, com.eqomply.rbisimplify.entitytype.EntityClassAliases.NONE);
    }

    /**
     * {@link #coverTypes(String)}, reading older class names too ({@link com.eqomply.rbisimplify.entitytype.EntityClassAliases}).
     * When the only types named are NBFCs, and only by older classes, the classes' layers and NBFC types come with them.
     */
    public static CoverTypes coverTypes(String sentence, com.eqomply.rbisimplify.entitytype.EntityClassAliases aliases) {
        CoverTypes plain = coverTypesOnly(sentence);
        if (sentence == null || aliases == null || aliases.isEmpty()) return plain;
        String cleaned = sentence.toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("\\b(other than|excluding|except|but not)\\b[^,;.]*", " ");
        var found = aliases.find(cleaned);
        if (found.isEmpty()) return plain;
        Set<String> types = new LinkedHashSet<>(plain == null ? Set.of() : plain.types());
        found.aliases().forEach(a -> types.add(a.entityType()));
        boolean nbfcOnlyByClass = types.equals(Set.of("NBFC")) && !TYPES.get("NBFC").matcher(aliases.without(cleaned)).find();
        return new CoverTypes(types, sentence, nbfcOnlyByClass ? found.layers() : List.of(), nbfcOnlyByClass ? found.nbfcTypes() : List.of(), found);
    }

    private static CoverTypes coverTypesOnly(String sentence) {
        if (sentence == null) return null;
        String s = sentence.toLowerCase(Locale.ROOT).replace('’', '\'');
        String prev;
        do { prev = s; s = s.replaceAll("\\([^()]*\\)", " "); } while (!s.equals(prev));
        s = s.replaceAll("\\b(other than|excluding|except|but not)\\b[^,;.]*", " ");
        s = s.replaceAll("\\s+", " ");
        Set<String> found = new LinkedHashSet<>();
        String rest = s;
        for (Map.Entry<String, Pattern> e : TYPES.entrySet()) {
            Matcher m = e.getValue().matcher(rest);
            if (m.find()) {
                found.add(e.getKey());
                rest = m.replaceAll(" ");
            }
        }
        if (found.isEmpty()) return null;
        return new CoverTypes(found, sentence);
    }

    static List<RbiPageParser.Para> paras(RbiPageParser.Page page) {
        List<RbiPageParser.Para> out = new ArrayList<>();
        for (RbiPageParser.Chapter c : page.chapters()) out.addAll(c.paragraphs());
        return out;
    }

    static String sentenceWith(String body, String... needles) {
        for (String block : body.split("\n\n")) {
            for (String s : SENTENCE_END.split(block)) {
                String l = s.toLowerCase(Locale.ROOT);
                for (String n : needles) if (l.contains(n)) return s.trim().replaceFirst("^\\([ivxa-z0-9]{1,4}\\)\\s*", "");
            }
        }
        return null;
    }

    static String firstSentence(String body) {
        if (body == null || body.isBlank()) return null;
        String block = body.split("\n\n")[0];
        return SENTENCE_END.split(block)[0].trim();
    }

    /** Shortens at a word boundary and marks the cut, so a reader knows the sentence goes on at RBI. */
    static String trim(String s, int max) {
        if (s == null) return null;
        if (s.length() <= max) return s;
        int cut = s.lastIndexOf(' ', max);
        return s.substring(0, cut < 0 ? max : cut) + " …";
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(15)
    public static final class Description extends PartDescription {
        public Description() {
            super("rbi-text-facts", "Who it covers and when it starts",
                    "Read RBI's pages, for documents whose cover is still \"pending\".",
                    List.of(
                            "Who it covers: the first sentence in a paragraph headed \"Applicability\", or one that says \"shall apply to\". Without one, the line saying who the document is addressed to.",
                            "The entity types named in that sentence become the document's rule, with the sentence quoted as the reason.",
                            "Words in brackets, and words after \"other than\", \"excluding\", \"except\" or \"but not\", are left out before the types are read, because they name the entities left out.",
                            "Older class names such as NBFC-D or NBFC-ND-SI are read through the table of older names: when the sentence names NBFCs only by such classes, the rule also asks for the layers and NBFC types they fix, and the reason says how each maps.",
                            "When it starts: the first sentence that says \"come into effect\", \"come into force\", \"effective from\", \"with immediate effect\" or \"take effect\". Its first date is when the document comes into force, except for drafts.",
                            "The summary lines quote RBI's own sentences. The only words added are short labels such as \"Who it covers\"."),
                    List.of(
                            "Entity types are found by their names and short forms only. A sentence that describes who it covers in other words gives no rule, and the cover stays pending for an editor.",
                            "Housing finance companies are read as NBFCs, and payment system operators as payment aggregators.",
                            "Only the first such sentence is read. A later paragraph that widens or narrows who it covers is not.",
                            "A start date written in a way the date reader doesn't know leaves the document coming into force on its issue date."));
        }
    }
}
