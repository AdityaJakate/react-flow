package com.eqomply.rbisimplify.obligation;

import java.util.List;

/**
 * The stored RBI text an obligation's citation can be read in: its own document's paragraphs first, then those of the
 * documents it changes (an amendment's "new paragraph 101A" lives in the Direction it amends). Pure.
 */
public record CitedText(List<ParagraphIndex> texts) {
    public static final CitedText NONE = new CitedText(List.of());

    public CitedText { texts = List.copyOf(texts); }

    /** The paragraphs the citation names, from the first text that holds any of them; empty when none is stored. */
    public List<ParagraphIndex.Para> paragraphsFor(String citation) {
        for (ParagraphIndex index : texts) {
            List<ParagraphIndex.Para> found = index.paragraphsFor(citation);
            if (!found.isEmpty()) return found;
        }
        return List.of();
    }

    /** The text of the paragraphs {@link #paragraphsFor} finds. */
    public List<String> sourcesFor(String citation) {
        return paragraphsFor(citation).stream().map(ParagraphIndex.Para::body).toList();
    }
}
