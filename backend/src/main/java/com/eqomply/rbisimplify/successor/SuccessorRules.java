package com.eqomply.rbisimplify.successor;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.eqomply.rbisimplify.obligation.DueText;
import com.eqomply.rbisimplify.obligation.ObligationMatcher;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;

/**
 * Where a duty went when it stopped applying: the live duty of the successor document that carries the same RBI words
 * (carried into), one that says it with changes (changed in), or none. Pairs are found with {@link ObligationMatcher}:
 * best scores first, each duty used once. Paragraph numbers are not compared, because a successor document numbers its
 * paragraphs its own way. Pure.
 */
public final class SuccessorRules {
    private SuccessorRules() {}

    /** At least this share of the two titles' words together, for "changed in". */
    static final double MIN_TITLE_OVERLAP = 0.5;
    /** At least this share of the two RBI sentences' words together, for "changed in". */
    static final double MIN_QUOTE_OVERLAP = 0.6;
    static final double IDENTICAL = 2;

    public enum Kind {
        CARRIED_INTO("carried_into"), CHANGED_IN("changed_in"), DROPPED_BY_RBI("dropped_by_rbi"), UNKNOWN("unknown");

        public final String value;

        Kind(String value) { this.value = value; }

        /** Carried into and changed in name a successor duty; the others don't. */
        public boolean namesSuccessor() { return this == CARRIED_INTO || this == CHANGED_IN; }

        /** @throws IllegalArgumentException for another value (a 400) */
        public static Kind of(String value) {
            for (Kind k : values()) if (k.value.equals(value)) return k;
            throw new IllegalArgumentException("kind must be one of carried_into, changed_in, dropped_by_rbi, unknown, not \"" + value + "\".");
        }
    }

    /** A duty as the rules compare it: its code, title and RBI's sentence (null when none is shown). */
    public record Duty(String code, String title, String quote) {}

    /** What the rules decided for one retired duty. {@code score}: 0 to 1, how close the successor is (null without one). */
    public record Decision(String retiredCode, Kind kind, String successorCode, Double score, String note) {}

    /** A possible successor for the editor's picker. */
    public record Candidate(String code, double score) {}

    /** Same RBI sentence, or (when neither has a sentence) the same title. */
    static boolean identical(Duty a, Duty b) {
        String qa = norm(a.quote()), qb = norm(b.quote());
        if (!qa.isEmpty() && !qb.isEmpty()) return qa.equals(qb);
        if (!qa.isEmpty() || !qb.isEmpty()) return false;
        String ta = norm(a.title());
        return !ta.isEmpty() && ta.equals(norm(b.title()));
    }

    /**
     * {@value #IDENTICAL} for the same words ({@link #identical}); else the larger of the title and sentence word overlaps
     * when either is high enough; else 0.
     */
    static double score(Duty retired, Duty candidate) {
        if (identical(retired, candidate)) return IDENTICAL;
        double title = ObligationMatcher.jaccard(words(retired.title()), words(candidate.title()));
        double quote = norm(retired.quote()).isEmpty() || norm(candidate.quote()).isEmpty() ? 0
                : ObligationMatcher.jaccard(words(retired.quote()), words(candidate.quote()));
        double best = 0;
        if (title >= MIN_TITLE_OVERLAP) best = title;
        if (quote >= MIN_QUOTE_OVERLAP) best = Math.max(best, quote);
        return best;
    }

    /**
     * Decides for each retired duty: carried into the candidate with the same words, changed in the closest one close
     * enough, else {@code whenNone} (unknown when the successor document is known but no duty matches; dropped by RBI
     * for a paragraph an amendment deleted).
     */
    public static List<Decision> decide(List<Duty> retired, List<Duty> candidates, Kind whenNone) {
        List<Decision> out = new ArrayList<>();
        for (ObligationMatcher.Match<Duty, Duty> m : ObligationMatcher.match(retired, candidates,
                (i, j) -> score(retired.get(i), candidates.get(j)))) {
            if (m.existing() == null) continue;
            Duty r = m.existing();
            if (m.incoming() == null) {
                out.add(new Decision(r.code(), whenNone, null, null, candidates.isEmpty() ? "No live duty of a successor document."
                        : "No live duty of the successor documents says the same."));
                continue;
            }
            Duty c = m.incoming();
            boolean same = identical(r, c);
            double s = same ? 1.0 : round(score(r, c));
            out.add(new Decision(r.code(), same ? Kind.CARRIED_INTO : Kind.CHANGED_IN, c.code(), s,
                    same ? "Same words as " + c.code() + "." : Math.round(s * 100) + "% of the words shared with " + c.code() + "."));
        }
        return out;
    }

    /** Up to {@code max} live duties closest to a retired one, best first, for the editor to pick from. */
    public static List<Candidate> candidates(Duty retired, List<Duty> live, int max) {
        List<Candidate> out = new ArrayList<>();
        for (Duty d : live) {
            double s = identical(retired, d) ? 1.0 : Math.max(ObligationMatcher.jaccard(words(retired.title()), words(d.title())),
                    norm(retired.quote()).isEmpty() || norm(d.quote()).isEmpty() ? 0
                            : ObligationMatcher.jaccard(words(retired.quote()), words(d.quote())));
            if (s > 0) out.add(new Candidate(d.code(), round(s)));
        }
        out.sort(Comparator.comparingDouble(Candidate::score).reversed().thenComparing(Candidate::code));
        return out.size() <= max ? out : out.subList(0, max);
    }

    /** "Carried into FRM-021", "Changed in FRM-021", "Dropped by RBI on 1 Jun 2026", "Where it went isn't known yet". */
    public static String line(Kind kind, String successorCode, LocalDate on) {
        return switch (kind) {
            case CARRIED_INTO -> successorCode == null ? "Carried into a duty that has since gone" : "Carried into " + successorCode;
            case CHANGED_IN -> successorCode == null ? "Changed in a duty that has since gone" : "Changed in " + successorCode;
            case DROPPED_BY_RBI -> on == null ? "Dropped by RBI" : "Dropped by RBI on " + DueText.date(on);
            case UNKNOWN -> "Where it went isn't known yet";
        };
    }

    private static double round(double s) {
        return Math.round(s * 1000) / 1000.0;
    }

    private static String norm(String s) {
        return ObligationMatcher.normalise(s);
    }

    private static Set<String> words(String s) {
        String n = norm(s);
        return n.isEmpty() ? Set.of() : new HashSet<>(Arrays.asList(n.split(" ")));
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(49)
    public static final class Description extends PartDescription {
        public Description() {
            super("successor-rules", "Where a retired duty went",
                    "Apply amendments (apply-amendments), for duties whose document was withdrawn, superseded or repealed, or whose paragraph an amendment deleted.",
                    List.of(
                            "The successor documents are the document that ended this one, the documents RBI's withdrawn list and repeal annexes say its circulars went to, and, for a deleted paragraph, the same document.",
                            "A live duty of a successor document with the same RBI sentence, or the same title when neither has a sentence, is where the duty was carried into.",
                            "Otherwise the closest live duty is where it was changed, when at least half of the two titles' words, or 60% of the two sentences' words, are shared.",
                            "Pairs are matched best first, and each duty is matched once at most.",
                            "With no match, a duty whose paragraph an amendment deleted was dropped by RBI on the amendment's date; any other is not known yet, and an editor decides.",
                            "The rules work it out again on every run until an editor answers; an editor's answer is never changed by the rules."),
                    List.of(
                            "Matching goes by words, not meaning: a duty RBI rewrote in other words is left to an editor.",
                            "A duty split across two successor duties is matched to one of them only.",
                            "A withdrawn circular with no successor on RBI's lists has no successor document, so its duties stay unknown until an editor decides."));
        }
    }
}
