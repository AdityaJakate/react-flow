package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.QuoteSpan;

import java.util.List;
import java.util.Objects;

/**
 * Fingerprints of what an editor was shown when deciding: RBI's text beside the duty and the duty's own line. Stored
 * with each verdict, and compared with the screen's copy so a verdict on words that changed meanwhile is refused. Pure.
 */
public final class ReviewFingerprints {
    private ReviewFingerprints() {}

    /** SHA-256 of the paragraph texts shown, in order; else of the stored quote; null when there is neither. */
    public static String textSha(List<String> paragraphTexts, String storedQuote) {
        if (paragraphTexts != null && !paragraphTexts.isEmpty()) return QuoteSpan.sha(String.join("\n\n", paragraphTexts));
        return storedQuote == null ? null : QuoteSpan.sha(storedQuote);
    }

    /** SHA-256 of the duty's line as shown: title, plain line, due wording, citation and quote. */
    public static String aiLineSha(Obligation o) {
        return QuoteSpan.sha(String.join("\n", Objects.toString(o.title, ""), Objects.toString(o.plain, ""),
                Objects.toString(o.dueText, ""), Objects.toString(o.para, ""), Objects.toString(o.quote, "")));
    }
}
