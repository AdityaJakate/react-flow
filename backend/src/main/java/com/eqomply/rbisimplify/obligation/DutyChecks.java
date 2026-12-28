package com.eqomply.rbisimplify.obligation;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The automatic checks on one AI duty, each true, false or null when it can't be checked (RBI's text isn't stored):
 * the quoted sentence is found exactly where it says in RBI's stored paragraph, every figure is in the cited text
 * ({@link FactCheck}), the meaning words keep their direction ({@link MeaningWords}), and the due wording was read by
 * {@link DueRuleParser}. A duty passes them all only when all four are true and its quote isn't waiting to be matched
 * to its chapter again. Pure.
 *
 * @param problems one plain line for each check that failed or couldn't run, for the editor's review screen
 */
public record DutyChecks(Boolean sentenceFound, Boolean factsMatch, Boolean meaningKept, Boolean dueRead, List<String> problems) {
    public static final String NO_TEXT = "Can't check: RBI's text isn't stored.";
    public static final String SENTENCE_NOT_FOUND = "The quoted sentence isn't where it says in RBI's stored text of the cited paragraph.";
    public static final String AMBIGUOUS = "The citation fits paragraphs in more than one chapter, so the quote can't be placed.";
    public static final String AWAITING_REANCHOR = "This quote waits for the re-anchor job to place it on its exact sentence in RBI's text.";
    public static final String NOT_PLACED = "The quote hasn't been placed on its exact sentence yet: the re-anchor job does that.";
    public static final String DUE_NOT_READ = "The due wording couldn't be read as a date or frequency: ";
    public static final String FIGURES_PREFIX = "Not in RBI's text: ";

    public DutyChecks {
        problems = List.copyOf(problems);
    }

    /** Nothing checked yet. */
    public static final DutyChecks NONE = new DutyChecks(null, null, null, null, List.of());

    /** True when every check is true and nothing holds the quote back: the line may be labelled as passing automatic checks. */
    public boolean allPassed() {
        return Boolean.TRUE.equals(sentenceFound) && Boolean.TRUE.equals(factsMatch) && Boolean.TRUE.equals(meaningKept)
                && Boolean.TRUE.equals(dueRead);
    }

    /**
     * What one duty is checked on.
     *
     * @param span             the exact-sentence check ({@link QuoteVerifier#verifySpan})
     * @param placed           the quote has offsets in RBI's paragraph text, so a NOT_FOUND means it isn't there
     * @param ambiguous        its citation fits paragraphs in several chapters
     * @param awaitingReanchor its quote is hidden until the re-anchor job places it
     * @param sentence         the quoted sentence with its proviso; null when there is none
     * @param source           RBI's text of the cited paragraphs, else the stored quote; null when neither is there
     * @param cited            the paragraphs it cites, for {@link FactCheck}
     */
    public record Input(QuoteVerifier.Result span, boolean placed, boolean ambiguous, boolean awaitingReanchor, String sentence, String source,
                        List<String> cited, String title, String plain, String dueText) {}

    public static DutyChecks run(Input in) {
        List<String> problems = new ArrayList<>();
        Boolean sentence = switch (in.span()) {
            case VERIFIED -> true;
            case NOT_FOUND -> false;
            case NO_QUOTE, NO_SOURCE -> null;
        };
        if (in.ambiguous()) { sentence = false; problems.add(AMBIGUOUS); }
        else if (in.awaitingReanchor()) problems.add(AWAITING_REANCHOR);
        else if (Boolean.FALSE.equals(sentence)) problems.add(in.placed() ? SENTENCE_NOT_FOUND : NOT_PLACED);

        FactCheck.Result facts = FactCheck.check(java.util.Arrays.asList(in.title(), in.plain(), in.dueText()), in.source(), in.cited());
        if (facts.status() == FactCheck.Status.MISMATCH) problems.add(FIGURES_PREFIX + String.join(", ", facts.missing()));

        MeaningWords.Result meaning = MeaningWords.check(in.sentence(), Objects.toString(in.title(), ""), in.plain());
        problems.addAll(meaning.problems());

        boolean due = DueRuleParser.readsDueText(in.dueText());
        if (!due) problems.add(DUE_NOT_READ + "\"" + in.dueText().strip() + "\"");

        if (sentence == null) problems.add(0, NO_TEXT);
        return new DutyChecks(sentence, facts.passed(), meaning.passed(), due, problems);
    }
}
