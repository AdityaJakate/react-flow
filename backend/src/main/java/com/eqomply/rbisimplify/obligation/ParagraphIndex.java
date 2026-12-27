package com.eqomply.rbisimplify.obligation;

import java.util.*;

/**
 * The stored text of one document's paragraphs, found by the citations obligations use: "12", "12, 14", "41(1)",
 * "Ch IIIA" or "Intro" (the preamble). A paragraph whose stored text begins "In short" is an editor's summary,
 * not RBI's words, so it is never a source for a quote. Built the same way by the AI path and the backfill.
 */
public final class ParagraphIndex {
    /** One stored paragraph. */
    public record Para(String no, String chapterCode, String chapterName, String body) {}

    private final Map<String, List<Para>> byNo = new HashMap<>();
    private final Map<String, List<Para>> byChapter = new HashMap<>();
    private final String preamble;

    public ParagraphIndex(Collection<Para> paragraphs, String preamble) {
        for (Para p : paragraphs) {
            if (!isRbiText(p.body())) continue;
            byNo.computeIfAbsent(key(p.no()), k -> new ArrayList<>()).add(p);
            for (String c : chapterKeys(p)) byChapter.computeIfAbsent(c, k -> new ArrayList<>()).add(p);
        }
        this.preamble = isRbiText(preamble) ? preamble : null;
    }

    public static final ParagraphIndex EMPTY = new ParagraphIndex(List.of(), null);

    /** The index of a document loaded with its chapters. */
    public static ParagraphIndex of(com.eqomply.rbisimplify.document.Document d) {
        List<Para> paras = new ArrayList<>();
        for (var c : d.chapters) for (var p : c.paragraphs) paras.add(new Para(p.no, c.code, c.name, p.body));
        return new ParagraphIndex(paras, d.preamble);
    }

    public boolean isEmpty() { return byNo.isEmpty() && preamble == null; }

    /** The text of every paragraph the citation names; empty when none of them is stored. */
    public List<String> sourcesFor(String citation) {
        return paragraphsFor(citation).stream().map(Para::body).toList();
    }

    /** The paragraphs a citation names, the preamble as a paragraph numbered "Intro"; empty when none is stored. */
    public List<Para> paragraphsFor(String citation) {
        List<Para> out = new ArrayList<>();
        if (citation == null) return out;
        for (String part : citation.split("[,;]| and ")) {
            String k = key(part);
            if (k.isEmpty()) continue;
            if (k.equals("intro") || k.equals("preamble")) {
                if (preamble != null) out.add(new Para("Intro", null, null, preamble));
            } else if (k.startsWith("ch ") || k.startsWith("chapter ")) {
                out.addAll(byChapter.getOrDefault(k.substring(k.indexOf(' ') + 1).strip(), List.of()));
            } else {
                out.addAll(byNo.getOrDefault(k, byNo.getOrDefault(base(k), List.of())));
            }
        }
        return out;
    }

    /** "41(1)" falls back to "41" when only the whole paragraph is stored. */
    private static String base(String k) {
        int i = k.indexOf('(');
        return i > 0 ? k.substring(0, i).strip() : k;
    }

    private static List<String> chapterKeys(Para p) {
        List<String> keys = new ArrayList<>();
        if (p.chapterCode() != null) keys.add(p.chapterCode().strip().toLowerCase(Locale.ROOT));
        if (p.chapterName() != null) {
            String n = p.chapterName().strip().toLowerCase(Locale.ROOT);
            if (n.startsWith("chapter ")) keys.add(n.substring(8).split("[\\s:–-]+")[0]);
        }
        return keys;
    }

    /** A paragraph number as citations are compared: "Para 12." and "12" are the same. */
    public static String key(String no) {
        return no == null ? "" : no.toLowerCase(Locale.ROOT).replaceFirst("^(para(graph)?\\.?\\s*)", "")
                .replaceAll("[\\s.]+$", "").replaceAll("\\s+", " ").strip();
    }

    private static boolean isRbiText(String body) {
        return body != null && !body.isBlank() && !body.stripLeading().toLowerCase(Locale.ROOT).startsWith("in short");
    }
}
