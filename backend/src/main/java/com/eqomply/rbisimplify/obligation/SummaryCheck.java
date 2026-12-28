package com.eqomply.rbisimplify.obligation;

import java.util.ArrayList;
import java.util.List;

/**
 * The figures check ({@link FactCheck}) on each sentence of an AI summary, against the paragraphs that sentence cites.
 * The summary is labelled as passing automatic checks only when every sentence cites a paragraph and every figure in
 * it is found there; otherwise it stays an AI draft. Pure.
 *
 * @param label     "AUTO_CHECKED" or "AI_UNCHECKED", as source tags are spelled
 * @param sentences one per summary sentence, in order
 */
public record SummaryCheck(String label, List<Sentence> sentences) {
    public static final String NO_CITATION = "This sentence cites no paragraph.";
    public static final String NO_TEXT = DutyChecks.NO_TEXT;

    /** {@code factsMatch}: true, false, or null when the cited text isn't stored or nothing is cited. */
    public record Sentence(String text, List<String> paragraphs, Boolean factsMatch, List<String> problems) {}

    public static SummaryCheck of(List<String> summary, List<List<String>> citations, ParagraphIndex index) {
        List<Sentence> out = new ArrayList<>();
        boolean all = !summary.isEmpty();
        for (int i = 0; i < summary.size(); i++) {
            List<String> cited = citations != null && i < citations.size() && citations.get(i) != null ? citations.get(i) : List.of();
            String text = summary.get(i);
            if (cited.isEmpty()) {
                out.add(new Sentence(text, List.of(), null, List.of(NO_CITATION)));
                all = false;
                continue;
            }
            List<String> bodies = new ArrayList<>();
            for (String c : cited) bodies.addAll(index.sourcesFor(c));
            FactCheck.Result r = FactCheck.check(List.of(text), String.join("\n\n", bodies), cited);
            List<String> problems = switch (r.status()) {
                case MATCH -> List.of();
                case MISMATCH -> List.of(DutyChecks.FIGURES_PREFIX + String.join(", ", r.missing()));
                case NO_SOURCE -> List.of(NO_TEXT);
            };
            if (r.status() != FactCheck.Status.MATCH) all = false;
            out.add(new Sentence(text, List.copyOf(cited), r.passed(), problems));
        }
        return new SummaryCheck(all ? SourceTag.Kind.AUTO_CHECKED.name() : SourceTag.Kind.AI_UNCHECKED.name(), List.copyOf(out));
    }
}
