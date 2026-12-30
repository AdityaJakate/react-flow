package com.eqomply.rbisimplify.obligation;

import java.time.Instant;
import java.util.*;

/**
 * Works out one AI obligation's automatic checks ({@link DutyChecks}) from what is stored: its exact-sentence quote
 * against RBI's stored text, its figures against the cited paragraphs (or its stored quote when they aren't stored),
 * its meaning words, its due wording. Also says whether its quote waits for the re-anchor job. Used when the AI's
 * answer is stored, by the re-anchor job and by the morning trust check, so all three agree. Pure.
 */
public final class ObligationChecks {
    private ObligationChecks() {}

    /**
     * Updates {@code o}'s checks, its awaiting-re-anchor flag and, for a quote placed in RBI's text, whether that quote
     * is shown ({@link Obligation#quoteVerified}). Lines that aren't the AI's are left as they are.
     *
     * @param text           the RBI text its citation can be read in
     * @param ownTextStored  its own document's paragraph text is stored
     * @param numbersRepeat  its own document numbers paragraphs again in each chapter
     */
    public static void refresh(Obligation o, CitedText text, boolean ownTextStored, boolean numbersRepeat, Instant at) {
        if (!Obligation.SOURCE_AI.equals(o.source)) return;
        boolean placed = Obligation.ANCHOR_PARAGRAPH.equals(o.quoteAnchor);
        o.awaitingReanchor = !placed && o.quote != null && ownTextStored && (numbersRepeat || Obligation.ANCHOR_STORED_QUOTE.equals(o.quoteAnchor));

        QuoteVerifier.Result span;
        if (o.quote == null) span = QuoteVerifier.Result.NO_QUOTE;
        else if (placed) span = QuoteVerifier.verifySpan(o.quote, o.quoteStart, o.quoteEnd, o.quoteSourceSha, text.everySourceFor(o.quotePara));
        else span = text.sourcesFor(o.para).isEmpty() ? QuoteVerifier.Result.NO_SOURCE : QuoteVerifier.Result.NOT_FOUND;
        if (placed) o.quoteVerified = span == QuoteVerifier.Result.VERIFIED;

        o.applyChecks(DutyChecks.run(new DutyChecks.Input(span, placed, o.citationAmbiguous, o.awaitingReanchor, o.quoteSentence(),
                source(o, text, placed), cited(o), o.title, o.plain, o.dueText)), at);
    }

    /** RBI's text of the paragraphs the duty cites, its quoted one first; else its stored quote; else null. */
    static String source(Obligation o, CitedText text, boolean placed) {
        LinkedHashSet<String> bodies = new LinkedHashSet<>();
        if (placed) bodies.addAll(text.sourcesFor(o.quotePara));
        if (!o.citationAmbiguous) bodies.addAll(text.sourcesFor(o.para));
        bodies.removeIf(b -> b == null || b.isBlank());
        if (!bodies.isEmpty()) return String.join("\n\n", bodies);
        return o.quote;
    }

    static List<String> cited(Obligation o) {
        List<String> out = new ArrayList<>();
        if (o.para != null) out.addAll(Arrays.asList(o.para.split("[,;]")));
        if (o.quotePara != null) out.add(o.quotePara);
        return out;
    }
}
