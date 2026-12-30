package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Finds the sentences of RBI's text that set a duty ("shall", "should", "must", "is required to", "are advised to",
 * ...) and says which live duty covers each: one whose exact quote overlaps the sentence, or one citing the same
 * paragraph whose title and plain line hold at least half of the sentence's words. A sentence no duty covers, whose
 * bearer ({@link BearerRules}) is the entity, is a possible missed duty. Pure.
 */
public final class DutySentenceScanner {
    private DutySentenceScanner() {}

    public static final String SOURCE_PARAGRAPH = "paragraph", SOURCE_STORED_QUOTE = "stored_quote";
    /** The share of a sentence's words a duty on the same paragraph must hold to cover it. */
    public static final double COVER_SHARE = 0.5;

    /** The words that make a sentence set a duty. */
    static final Pattern DUTY = Pattern.compile("\\b(shall|should|must|(?:is|are) required to|(?:is|are) advised to|(?:is|are) directed to)\\b",
            Pattern.CASE_INSENSITIVE);
    /** Duty words that only define, name, start, apply or amend the text: such a sentence sets no duty. */
    static final Pattern NOT_A_DUTY = Pattern.compile("\\b(?:shall|will|should)\\s+(?:be\\s+called|be\\s+known\\s+as|be\\s+cited\\s+as"
            + "|come\\s+into\\s+(?:force|effect)|mean|(?:have|bear|carry)\\s+the\\s+(?:same\\s+)?meanings?|be\\s+deemed|be\\s+construed|be\\s+read\\s+as"
            + "|stand\\s+(?:repealed|withdrawn|deleted|amended|substituted|modified)|be\\s+(?:substituted|inserted|omitted|renumbered|deleted|replaced))\\b",
            Pattern.CASE_INSENSITIVE);
    /**
     * "Shall include" defines only when what includes is a defined term ("'Bank' shall include ...", "the term ... shall
     * include"); "The policy shall include ..." sets what a policy must hold, which is a duty.
     */
    static final Pattern INCLUDES = Pattern.compile("\\b(?:shall|will|should)\\s+(?:also\\s+)?include\\b", Pattern.CASE_INSENSITIVE);
    static final Pattern DEFINED_TERM = Pattern.compile("^[\\s(]*(?:[a-z0-9]{1,6}[).]\\s*)?['\"\u2018\u201c]|\\b(?:term|expression|words?)\\b",
            Pattern.CASE_INSENSITIVE);
    /** A definition: "'X' means a person who is required to ..." has its duty word after "means". */
    static final Pattern MEANS = Pattern.compile("\\bmeans\\b", Pattern.CASE_INSENSITIVE);
    /** A subject that is the document itself: "These Directions shall apply to ...". */
    static final Pattern DOCUMENT_SUBJECT = Pattern.compile("^(?:the|these|this)\\s+(?:master\\s+|amendment\\s+|revised\\s+)?(?:directions?|instructions?"
            + "|guidelines?|circulars?|notifications?|amendments?|provisions?|regulations?|rules|scheme|framework)\\b", Pattern.CASE_INSENSITIVE);

    /**
     * Text to scan. {@code para}: the paragraph's label ("IV/2", "5.1", "Intro"), as duty citations resolve; for a
     * stored quote, the quoting duty's first cited paragraph. {@code owner}: for a stored quote, the duty whose quote it is.
     */
    public record Source(String para, String address, String kind, String text, String owner) {}

    /**
     * A live duty. {@code paras}: the labels its citation names. {@code quotePara}, {@code quoteStart},
     * {@code quoteEnd}, {@code quoteAnchor}: where its exact sentence is placed.
     */
    public record Duty(String code, Set<String> paras, String quotePara, Integer quoteStart, Integer quoteEnd, String quoteAnchor,
                       String title, String plain) {}

    /** A duty sentence found. {@code coveredBy}: the duty that covers it, or null. */
    public record Found(String para, String address, String kind, int start, int end, String sentence, String sha, String bearer,
                        String coveredBy) {
        /** Not covered and the entity's: a possible missed duty. */
        public boolean possiblyMissed() { return coveredBy == null && BearerRules.ENTITY.equals(bearer); }
    }

    /** True when the sentence has duty words and isn't only a definition, a title, a start or an amendment. */
    public static boolean dutySentence(String s) {
        if (s == null) return false;
        java.util.regex.Matcher duty = DUTY.matcher(s);
        if (!duty.find() || NOT_A_DUTY.matcher(s).find()) return false;
        java.util.regex.Matcher means = MEANS.matcher(s);
        if (means.find() && means.start() < duty.start()) return false;
        String subject = BearerRules.subject(s);
        if (INCLUDES.matcher(s).find() && (subject == null || DEFINED_TERM.matcher(subject).find())) return false;
        return subject == null || !DOCUMENT_SUBJECT.matcher(subject).find();
    }

    /** Every duty sentence of the sources, once each per paragraph, with its bearer and the duty that covers it. */
    public static List<Found> scan(List<Source> sources, List<Duty> duties) {
        Map<String, Found> out = new LinkedHashMap<>();
        for (Source src : sources) {
            if (src.text() == null || src.text().isBlank()) continue;
            for (QuoteSpan u : SentencePicker.units(src.text())) {
                String sentence = u.in(src.text());
                if (!dutySentence(sentence)) continue;
                String sha = QuoteSpan.sha(sentence);
                String key = src.para() + "|" + sha;
                String covered = coveredBy(src, u, sentence, duties);
                Found prev = out.get(key);
                if (prev != null) {
                    if (prev.coveredBy() == null && covered != null)
                        out.put(key, new Found(prev.para(), prev.address(), prev.kind(), prev.start(), prev.end(), prev.sentence(), sha,
                                prev.bearer(), covered));
                    continue;
                }
                out.put(key, new Found(src.para(), src.address(), src.kind(), u.start(), u.end(), sentence, sha, BearerRules.of(sentence), covered));
            }
        }
        return List.copyOf(out.values());
    }

    /** The first duty whose quote overlaps the sentence, else the first on the same paragraph that holds enough of its words. */
    static String coveredBy(Source src, QuoteSpan u, String sentence, List<Duty> duties) {
        for (Duty d : duties) {
            if (d.quoteStart() == null || d.quoteEnd() == null) continue;
            boolean samePlace = SOURCE_PARAGRAPH.equals(src.kind())
                    ? Obligation.ANCHOR_PARAGRAPH.equals(d.quoteAnchor()) && Objects.equals(d.quotePara(), src.para())
                    : Obligation.ANCHOR_STORED_QUOTE.equals(d.quoteAnchor()) && d.code().equals(src.owner());
            if (samePlace && d.quoteStart() < u.end() && u.start() < d.quoteEnd()) return d.code();
        }
        for (Duty d : duties) {
            if (d.paras().contains(src.para()) && share(sentence, d.title(), d.plain()) >= COVER_SHARE) return d.code();
        }
        return null;
    }

    /** The share of the sentence's content words that the duty's title and plain line hold. */
    public static double share(String sentence, String title, String plain) {
        Set<String> s = SentencePicker.words(sentence);
        if (s.isEmpty()) return 0;
        Set<String> d = SentencePicker.words(Objects.toString(title, "") + " " + Objects.toString(plain, ""));
        long held = s.stream().filter(d::contains).count();
        return (double) held / s.size();
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(43)
    public static final class Description extends PartDescription {
        public Description() {
            super("duty-sentence-scanner", "Possible missed duties",
                    "Find duty sentences (scan-duty-sentences), after each AI reading, after each editor's verdict on a document's duties, and the document completeness page.",
                    List.of(
                            "Every sentence of RBI's stored text is read, each paragraph and the opening text. When RBI's text isn't stored, the duties' stored quotes are read instead.",
                            "A duty sentence has \"shall\", \"should\", \"must\", \"is required to\", \"are advised to\" or \"are directed to\". \"Shall not\", \"no bank shall\", \"shall ensure\" and \"shall put in place\" are duty sentences too.",
                            "Sentences that only name, start, define or amend the text are not duty sentences: \"shall be called\", \"shall come into force\", \"shall mean\", \"shall have (or bear) the meaning\", \"shall stand deleted\", \"shall be substituted\", a definition whose duty word comes after \"means\", a defined term that \"shall include\" something, and a sentence whose subject is the document itself (\"These Directions shall apply to ...\"). \"The policy shall include ...\" is a duty sentence.",
                            "A sentence is covered when a live duty's exact quote overlaps it, or when a live duty citing the same paragraph holds at least half of the sentence's words in its title and plain line.",
                            "A sentence that is not the entity's duty (RBI's, a customer's, an auditor's or another body's, by the bearer rules) is set aside as not the entity's duty and never counts as missed.",
                            "Any other sentence no duty covers is a possible missed duty. Its document is \"extraction incomplete\" until an editor adds a duty for it, picks the duty that covers it, or says why it sets no duty.",
                            "An editor's decision stays while the sentence is in the text. A decision naming a duty that is later retired opens the sentence again.",
                            "The trust gate counts documents that apply today with open sentences, and the weekly email leaves those documents out."),
                    List.of(
                            "Sentences are split as the quote placer splits them, so a list item such as \"(a) ...;\" is its own sentence and an item with no duty word is not read.",
                            "\"May\" alone is not a duty word, so a permission that is really a duty in other words is not found.",
                            "Word overlap is a rough test: a duty that paraphrases a sentence in other words may not cover it, and the sentence then shows as possibly missed.",
                            "With only stored quotes to read, sentences of a paragraph that no duty quotes are never seen."));
        }
    }
}
