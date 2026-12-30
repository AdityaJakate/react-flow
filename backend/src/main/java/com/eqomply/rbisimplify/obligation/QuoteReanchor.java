package com.eqomply.rbisimplify.obligation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The cutover to exact quotes: places every live AI duty's quote on its exact sentence ({@link QuoteAnchor}). The
 * paragraph is the cited one whose stored text holds the stored quote (or any paragraph of the document that does,
 * when only one does); with no paragraph text stored, the stored quote itself stands in for the paragraph and the
 * sentence is picked inside it. Then the checks are worked out again. Never changes codes, titles, citations or
 * review state, and writes nothing to the change log. Safe to run again: a quote already placed and still exactly
 * where it says is left as it is.
 */
@Service
public class QuoteReanchor {
    private static final Logger log = LoggerFactory.getLogger(QuoteReanchor.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final CitedTextReader citedText;
    private final ObligationCheckBackfill checks;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean();

    public QuoteReanchor(JdbcTemplate jdbc, TransactionTemplate tx, CitedTextReader citedText, ObligationCheckBackfill checks, Clock clock) {
        this.jdbc = jdbc; this.tx = tx; this.citedText = citedText; this.checks = checks; this.clock = clock;
    }

    /**
     * What one run did, over the live AI duties it read. {@code anchored}: placed in RBI's stored paragraph text;
     * {@code noSource}: RBI's paragraph text isn't stored, so placed inside the stored quote (can't be checked yet);
     * {@code unchanged}: already placed and still exactly where it says; {@code ambiguous}: the citation and the
     * stored quote fit paragraphs in more than one chapter; {@code notFound}: RBI's text is stored but the stored quote
     * isn't in it; {@code noQuote}: no stored quote. {@code autoChecked}: how many now pass every automatic check.
     */
    public record Report(Instant ranAt, int liveAiDuties, int anchored, int noSource, int unchanged, int ambiguous, int notFound,
                         int noQuote, int autoChecked, int awaitingReanchor) {}

    /** One run on the calling thread, or null when one is already going. */
    public Report run() {
        if (!running.compareAndSet(false, true)) return null;
        try {
            return runNow();
        } finally {
            running.set(false);
        }
    }

    private Report runNow() {
        Map<Long, List<Obligation>> byDocument = checks.liveAiByDocument();
        CitedTextReader.Session texts = citedText.open();
        Instant now = clock.instant();
        int live = 0, anchored = 0, noSource = 0, unchanged = 0, ambiguous = 0, notFound = 0, noQuote = 0, auto = 0, awaiting = 0;
        List<Object[]> args = new ArrayList<>();
        for (var entry : byDocument.entrySet()) {
            CitedText text = texts.of(entry.getKey());
            ParagraphIndex own = texts.own(entry.getKey());
            for (Obligation o : entry.getValue()) {
                live++;
                Placing before = Placing.of(o);
                if (stillPlaced(o, text)) {
                    unchanged++;
                    // Placed before clauses were read: its address gains the clause the quote sits in.
                    if (Obligation.ANCHOR_PARAGRAPH.equals(o.quoteAnchor) && !o.locked(LockedFields.ADDRESS) && !o.locked(LockedFields.PARA)) {
                        QuoteAnchor.InPlace p = QuoteAnchor.inPlace(text.texts(), o.quotePara, o.quoteSourceSha, new QuoteSpan(o.quoteStart, o.quoteEnd));
                        if (p != null && p.address() != null) {
                            o.address = Obligation.cut(p.address(), Obligation.ADDRESS_MAX);
                            o.setClause(p.clause());
                        }
                    }
                } else {
                    QuoteAnchor.Anchor a = QuoteAnchor.anchor(text.texts(), o.para, o.quote, null, o.title, o.plain);
                    o.applyAnchor(a, now);
                    switch (a.outcome()) {
                        case PARAGRAPH -> anchored++;
                        case STORED_QUOTE -> noSource++;
                        case AMBIGUOUS -> ambiguous++;
                        case NOT_FOUND -> notFound++;
                        case NO_QUOTE -> noQuote++;
                    }
                }
                ObligationChecks.refresh(o, text, !own.isEmpty(), own.numbersRepeatAcrossChapters(), now);
                if (o.autoChecked()) auto++;
                if (o.awaitingReanchor) awaiting++;
                if (before.equals(Placing.of(o))) continue; // nothing to write
                args.add(new Object[]{o.quote, o.address, o.quoteStart, o.quoteEnd, o.quotePara, o.quoteSourceSha, o.quoteAnchor,
                        o.clauseLabel, o.clauseStart, o.clauseEnd,
                        o.anchoredAt == null ? null : Timestamp.from(o.anchoredAt), o.citationAmbiguous, o.awaitingReanchor, o.quoteVerified,
                        o.checkSentenceFound, o.checkFactsMatch, o.checkMeaningKept, o.checkDueRead, checks.toJson(o.checkProblems),
                        Timestamp.from(now), o.id});
            }
            if (args.size() >= ObligationCheckBackfill.BATCH) { write(args); args.clear(); }
        }
        write(args);
        Report r = new Report(now, live, anchored, noSource, unchanged, ambiguous, notFound, noQuote, auto, awaiting);
        log.info("Re-anchor quotes: {}", r);
        return r;
    }

    /** What the job writes, to tell whether a row changed. */
    private record Placing(String quote, String address, Integer start, Integer end, String para, String sha, String anchor,
                           String clause, Integer clauseStart, Integer clauseEnd,
                           boolean ambiguous, boolean awaiting, boolean verified, ObligationCheckBackfill.Stored checks) {
        static Placing of(Obligation o) {
            return new Placing(o.quote, o.address, o.quoteStart, o.quoteEnd, o.quotePara, o.quoteSourceSha, o.quoteAnchor,
                    o.clauseLabel, o.clauseStart, o.clauseEnd,
                    o.citationAmbiguous, o.awaitingReanchor, o.quoteVerified, ObligationCheckBackfill.Stored.of(o));
        }
    }

    private void write(List<Object[]> args) {
        if (args.isEmpty()) return;
        tx.executeWithoutResult(s -> jdbc.batchUpdate("""
                    update obligation set quote = ?, address = ?, quote_start = ?, quote_end = ?, quote_para = ?, quote_source_sha = ?,
                           quote_anchor = ?, clause_label = ?, clause_start = ?, clause_end = ?, anchored_at = ?, citation_ambiguous = ?, awaiting_reanchor = ?, quote_verified = ?,
                           check_sentence_found = ?, check_facts_match = ?, check_meaning_kept = ?, check_due_read = ?,
                           check_problems = ?::jsonb, checked_at = ? where id = ?""", args,
                    new int[]{Types.VARCHAR, Types.VARCHAR, Types.INTEGER, Types.INTEGER, Types.VARCHAR, Types.VARCHAR, Types.VARCHAR,
                            Types.VARCHAR, Types.INTEGER, Types.INTEGER, Types.TIMESTAMP, Types.BOOLEAN, Types.BOOLEAN, Types.BOOLEAN, Types.BOOLEAN, Types.BOOLEAN,
                            Types.BOOLEAN, Types.BOOLEAN, Types.VARCHAR, Types.TIMESTAMP, Types.BIGINT}));
    }

    /** Already placed, and still exactly where it says: in RBI's paragraph text, or inside itself while no text is stored. */
    public static boolean stillPlaced(Obligation o, CitedText text) {
        if (o.quote == null || o.quoteStart == null || o.quoteEnd == null || o.quoteSourceSha == null) return false;
        if (Obligation.ANCHOR_PARAGRAPH.equals(o.quoteAnchor)) {
            return QuoteVerifier.verifySpan(o.quote, o.quoteStart, o.quoteEnd, o.quoteSourceSha, text.everySourceFor(o.quotePara))
                    == QuoteVerifier.Result.VERIFIED;
        }
        return Obligation.ANCHOR_STORED_QUOTE.equals(o.quoteAnchor) && text.texts().stream().allMatch(ParagraphIndex::isEmpty)
                && o.quoteSourceSha.equals(QuoteSpan.sha(o.quote)) && o.quoteEnd <= o.quote.length();
    }
}
