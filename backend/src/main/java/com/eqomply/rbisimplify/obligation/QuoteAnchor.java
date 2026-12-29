package com.eqomply.rbisimplify.obligation;

import java.util.*;

/**
 * Places a duty's quote on the exact sentence of the exact paragraph it comes from: resolves the citation's address
 * ({@link ParagraphIndex#resolveAll}), picks the sentence ({@link SentencePicker}) and records where it sits and the
 * fingerprint of the paragraph's text. Used when the AI's answer is stored and by the re-anchor job. Pure.
 */
public final class QuoteAnchor {
    private QuoteAnchor() {}

    public enum Outcome {
        /** Placed in RBI's stored paragraph text. */
        PARAGRAPH,
        /** RBI's paragraph text isn't stored, so placed inside the stored quote itself; it can't be checked against RBI's text yet. */
        STORED_QUOTE,
        /** The citation (or the stored quote) fits paragraphs in more than one chapter. */
        AMBIGUOUS,
        /** RBI's text is stored but the citation names no paragraph of it, or the stored quote isn't in it. */
        NOT_FOUND,
        /** There is nothing to quote. */
        NO_QUOTE
    }

    /**
     * Where the quote went. {@code quote}: the text to store as the quote (the exact sentence for PARAGRAPH, the stored
     * quote unchanged for STORED_QUOTE); {@code body}: the text the span's offsets refer to; {@code quotePara}: that
     * paragraph's label ("IV/2", "5.1", "Intro"); {@code address}: as readers see it ("Ch IV, 2(1)(b)", "Para 5.1");
     * {@code source}: RBI's text for the figures check (the cited paragraphs, else the stored quote); {@code clause}: the
     * clause of the paragraph the quote sits in ({@link ClauseSpans}), offsets into {@code body}, or null for the whole
     * paragraph.
     */
    public record Anchor(Outcome outcome, String quote, String body, QuoteSpan span, String quotePara, String address,
                         String source, ClauseSpans.ClauseSpan clause) {
        public Anchor(Outcome outcome, String quote, String body, QuoteSpan span, String quotePara, String address, String source) {
            this(outcome, quote, body, span, quotePara, address, source, null);
        }

        public boolean placed() { return outcome == Outcome.PARAGRAPH || outcome == Outcome.STORED_QUOTE; }

        /** The quoted sentence with its proviso, or null. */
        public String sentence() { return span == null || body == null || !span.fits(body) ? null : span.in(body); }

        public String sha() { return body == null ? null : QuoteSpan.sha(body); }
    }

    /**
     * @param texts       RBI's stored text the citation can be read in, the duty's own document first; empty when none is stored
     * @param citation    the duty's paragraph citation, e.g. "IV/2, 5"
     * @param storedQuote the quote already stored (re-anchoring), or null when the quote is picked afresh
     * @param aiQuote     the AI's own quote, used when it is found word for word; may be null
     */
    public static Anchor anchor(List<ParagraphIndex> texts, String citation, String storedQuote, String aiQuote, String title, String plain) {
        boolean anyText = texts.stream().anyMatch(i -> !i.isEmpty());
        String stored = storedQuote == null || storedQuote.isBlank() ? null : storedQuote;
        if (!anyText) {
            String address = addressOf(citation);
            if (stored == null) return new Anchor(Outcome.NO_QUOTE, null, null, null, null, address, null);
            QuoteSpan span = SentencePicker.pick(stored, title, plain, aiQuote, null);
            return new Anchor(Outcome.STORED_QUOTE, stored, stored, span, firstPart(citation), address, stored);
        }

        ParagraphIndex index = null;
        List<ParagraphIndex.Resolution> parts = List.of();
        for (ParagraphIndex i : texts) {
            List<ParagraphIndex.Resolution> r = i.resolveAll(citation);
            if (r.stream().anyMatch(x -> x.status() != ParagraphIndex.Status.NOT_FOUND)) { index = i; parts = r; break; }
        }
        boolean ambiguous = parts.stream().anyMatch(r -> r.status() == ParagraphIndex.Status.AMBIGUOUS);
        List<Hit> candidates = new ArrayList<>();
        for (ParagraphIndex.Resolution r : parts)
            for (ParagraphIndex.Para p : r.paragraphs()) candidates.add(new Hit(index, p, r));

        if (stored != null) return reanchor(texts, candidates, stored, aiQuote, title, plain, parts);
        if (ambiguous) return new Anchor(Outcome.AMBIGUOUS, null, null, null, null, null, null);
        if (candidates.isEmpty()) return new Anchor(Outcome.NOT_FOUND, null, null, null, null, addressOf(citation), null);

        Hit best = null;
        SentencePicker.Picked bestPick = null;
        boolean bestInClause = false;
        for (Hit h : candidates) {
            // A citation of a clause that is in the paragraph: the sentence is picked from that clause first.
            ClauseSpans.ClauseSpan cited = citedClause(h);
            SentencePicker.Picked p = cited == null ? null : SentencePicker.pickScored(h.para().body(), title, plain, aiQuote, cited.span());
            boolean inClause = p != null;
            if (p == null) p = SentencePicker.pickScored(h.para().body(), title, plain, aiQuote, null);
            if (p == null) continue;
            boolean better = bestPick == null || (inClause && !bestInClause) || (inClause == bestInClause && p.score() > bestPick.score());
            if (better) { best = h; bestPick = p; bestInClause = inClause; }
        }
        if (best == null) return new Anchor(Outcome.NOT_FOUND, null, null, null, null, addressOf(citation), null);
        return placed(best, bestPick.span(), parts);
    }

    /** A paragraph a citation part names, with the index it is in. */
    private record Hit(ParagraphIndex index, ParagraphIndex.Para para, ParagraphIndex.Resolution part) {}

    /** The stored quote decides which paragraph: the cited ones first, else any paragraph of the stored text. */
    private static Anchor reanchor(List<ParagraphIndex> texts, List<Hit> candidates, String storedQuote, String aiQuote, String title,
                                   String plain, List<ParagraphIndex.Resolution> parts) {
        String stored = untruncated(storedQuote);
        List<Hit> hits = containing(candidates, stored);
        if (hits.isEmpty()) {
            List<Hit> everywhere = new ArrayList<>();
            for (ParagraphIndex i : texts) for (ParagraphIndex.Para p : i.paragraphsAndPreamble()) everywhere.add(new Hit(i, p, null));
            hits = containing(everywhere, stored);
        }
        if (hits.isEmpty()) return new Anchor(Outcome.NOT_FOUND, null, null, null, null, null, null);
        Set<String> chapters = new HashSet<>();
        for (Hit h : hits) chapters.add(h.para().chapterCode() + "|" + h.para().chapterName());
        if (chapters.size() > 1) return new Anchor(Outcome.AMBIGUOUS, null, null, null, null, null, null);
        Hit h = hits.get(0);
        QuoteSpan within = QuoteSpan.find(h.para().body(), stored);
        QuoteSpan span = SentencePicker.pick(h.para().body(), title, plain, aiQuote, within);
        return placed(h, span == null ? within : span, parts);
    }

    /**
     * A quote stored before exact sentences was the whole paragraph, cut at 1,500 characters with " …" at the end; the
     * part before the cut is RBI's words as stored, so that part is what is looked for.
     */
    static String untruncated(String stored) {
        String s = stored.strip();
        if (!s.endsWith("\u2026")) return stored;
        String head = s.substring(0, s.length() - 1).strip();
        return head.isEmpty() || head.contains("\u2026") ? stored : head;
    }

    private static List<Hit> containing(List<Hit> hits, String quote) {
        List<Hit> out = new ArrayList<>();
        Set<ParagraphIndex.Para> seen = new HashSet<>();
        for (Hit h : hits) if (seen.add(h.para()) && QuoteSpan.find(h.para().body(), quote) != null) out.add(h);
        return out;
    }

    /** A placed quote's address and clause, worked out again from where it already sits. */
    public record InPlace(String address, ClauseSpans.ClauseSpan clause) {}

    /**
     * For a quote already placed in paragraph {@code quotePara} (offsets {@code span} into the text whose SHA-256 is
     * {@code sha}): its address with the clause it sits in, as {@link #anchor} would give it. Null when that text isn't
     * among {@code texts} any more. Moves nothing.
     */
    public static InPlace inPlace(List<ParagraphIndex> texts, String quotePara, String sha, QuoteSpan span) {
        if (quotePara == null || sha == null || span == null) return null;
        for (ParagraphIndex index : texts) {
            for (ParagraphIndex.Resolution r : index.resolveAll(quotePara)) {
                for (ParagraphIndex.Para p : r.paragraphs()) {
                    if (p.body() == null || !sha.equals(QuoteSpan.sha(p.body()))) continue;
                    if ("Intro".equals(p.no()) && p.chapterCode() == null) return new InPlace("Intro", null);
                    ClauseSpans.ClauseSpan c = clauseOf(p.body(), span, null);
                    return new InPlace(index.address(p, c == null ? "" : ClauseSpans.suffix(c.label())), c);
                }
            }
        }
        return null;
    }

    /** The clause the citation part names, when the paragraph's text has it; else null. */
    private static ClauseSpans.ClauseSpan citedClause(Hit h) {
        if (h.part() == null || h.part().clause() == null || h.part().status() != ParagraphIndex.Status.FOUND) return null;
        return ClauseSpans.find(ClauseSpans.of(h.para().body()), h.part().clause());
    }

    /**
     * Where the quote sits: the clause the citation names when the quote is inside it, else the innermost clause that
     * holds the whole quote, else none (the whole paragraph).
     */
    static ClauseSpans.ClauseSpan clauseOf(String body, QuoteSpan span, String citedClause) {
        if (body == null || span == null || !span.fits(body)) return null;
        List<ClauseSpans.ClauseSpan> spans = ClauseSpans.of(body);
        if (spans.isEmpty()) return null;
        // A quoted sentence carries the proviso or Explanation that follows it; the sentence itself says where it sits.
        int end = span.end();
        for (ClauseSpans.ClauseSpan s : spans)
            if (s.kind() != ClauseSpans.Kind.CLAUSE && s.start() > span.start() && s.start() < end) end = s.start();
        while (end > span.start() && Character.isWhitespace(body.charAt(end - 1))) end--;
        ClauseSpans.ClauseSpan cited = citedClause == null ? null : ClauseSpans.find(spans, citedClause);
        if (cited != null && cited.contains(span.start(), end)) return cited;
        return ClauseSpans.innermost(spans, span.start(), end);
    }

    private static Anchor placed(Hit h, QuoteSpan span, List<ParagraphIndex.Resolution> parts) {
        String body = h.para().body();
        String label = "Intro".equals(h.para().no()) && h.para().chapterCode() == null ? "Intro" : h.index().label(h.para());
        boolean intro = "Intro".equals(label);
        ClauseSpans.ClauseSpan clause = intro ? null
                : clauseOf(body, span, h.part() != null && h.part().status() == ParagraphIndex.Status.FOUND ? h.part().clause() : null);
        // The address names the clause only as the paragraph's text has it, never as the citation guessed it.
        String address = intro ? "Intro" : h.index().address(h.para(), clause == null ? "" : ClauseSpans.suffix(clause.label()));
        // The figures may come from any of the paragraphs cited, so all of them are the source, the quoted one first.
        StringBuilder source = new StringBuilder(body);
        for (ParagraphIndex.Resolution r : parts) {
            if (!r.found() && r.status() != ParagraphIndex.Status.CHAPTER) continue;
            for (ParagraphIndex.Para p : r.paragraphs()) if (p != h.para()) source.append("\n\n").append(p.body());
        }
        return new Anchor(Outcome.PARAGRAPH, span == null ? null : span.in(body), body, span, label, address, source.toString(), clause);
    }

    /** "Para 34" for "34, 35"; "Intro" for the preamble; null for none. Used when no paragraph text is stored. */
    static String addressOf(String citation) {
        String first = firstPart(citation);
        if (first == null) return null;
        return first.equalsIgnoreCase("intro") ? "Intro" : first.toLowerCase(Locale.ROOT).startsWith("ch") ? first : "Para " + first;
    }

    /** The first part of a citation as written: "34" for "34, 35". */
    static String firstPart(String citation) {
        if (citation == null || citation.isBlank()) return null;
        String f = citation.split("[,;]| and ")[0].strip().replaceFirst("(?i)^para(graph)?\\.?\\s*", "");
        return f.isEmpty() ? null : f.length() > 60 ? f.substring(0, 60) : f;
    }
}
