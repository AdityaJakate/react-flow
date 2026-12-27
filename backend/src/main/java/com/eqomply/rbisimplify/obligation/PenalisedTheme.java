package com.eqomply.rbisimplify.obligation;

import java.util.*;

/**
 * Where RBI has penalised a document's themes: the paragraphs cited by penalties under the document and by the
 * document's own words on what happens on non-compliance, or the whole document when a penalty names no paragraph.
 * An obligation is on a penalised theme when it cites one of those paragraphs. Our mapping, not RBI's words. Pure.
 */
public final class PenalisedTheme {
    /** A note that cites only the document's introduction states the Act it is issued under, not a penalised theme. */
    private static final Set<String> INTRODUCTION = Set.of("intro", "introduction", "preamble");

    private boolean wholeDocument;
    private final List<String> paragraphs = new ArrayList<>();

    /** A penalty under the document, with the paragraph it was imposed under, or null when it names none. */
    public PenalisedTheme penalty(String para) {
        if (para == null || para.isBlank()) wholeDocument = true;
        else addParagraphs(para);
        return this;
    }

    /** One of the document's own notes on what happens on non-compliance, with the paragraphs it cites. */
    public PenalisedTheme note(Collection<String> paras) {
        for (String p : paras) if (p != null) addParagraphs(p);
        return this;
    }

    /** True when the obligation, citing {@code obligationPara}, is on one of these themes. */
    public boolean covers(String obligationPara) {
        if (wholeDocument) return true;
        for (String cited : parts(obligationPara))
            for (String penalised : paragraphs)
                if (sameOrNested(cited, penalised)) return true;
        return false;
    }

    private void addParagraphs(String citation) {
        for (String k : parts(citation)) if (!INTRODUCTION.contains(k)) paragraphs.add(k);
    }

    /** "12, 14 and 41(1)" → "12", "14", "41(1)", as {@link ParagraphIndex} reads a citation. */
    private static List<String> parts(String citation) {
        List<String> out = new ArrayList<>();
        if (citation == null) return out;
        for (String part : citation.split("[,;]| and ")) {
            String k = ParagraphIndex.key(part);
            if (!k.isEmpty()) out.add(k);
        }
        return out;
    }

    /** "41" and "41(1)" are the same theme; "5(1)" and "5(3)" are not. */
    private static boolean sameOrNested(String a, String b) {
        return a.equals(b) || a.startsWith(b + "(") || b.startsWith(a + "(");
    }
}
