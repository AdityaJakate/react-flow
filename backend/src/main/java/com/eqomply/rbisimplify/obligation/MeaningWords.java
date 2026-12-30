package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks that an AI line keeps the direction of RBI's meaning words: "shall" stays a must, "shall not" stays a must
 * not, "may" stays a may, "not less than" stays a floor, "not more than" stays a ceiling, and a condition ("provided
 * that", "subject to", "except", "unless") is still a condition. For each meaning word in the quoted sentence (and its
 * proviso) the line, its title and plain words together, must hold a word of the same direction. A word dropped or
 * turned round fails, and "shall" turned into "may" always fails. Pure.
 */
public final class MeaningWords {
    private MeaningWords() {}

    public enum Status {
        /** Every meaning word in the sentence keeps its direction (or the sentence has none). */
        PASS,
        /** At least one is dropped or turned round. */
        FAIL,
        /** There is no quoted sentence to read. */
        NO_SOURCE
    }

    /** {@code found}: the meaning words in RBI's sentence; {@code problems}: one plain line each, e.g. "Meaning word dropped: provided that". */
    public record Result(Status status, List<String> found, List<String> problems) {
        public Boolean passed() { return status == Status.NO_SOURCE ? null : status == Status.PASS; }
    }

    /** A direction a meaning word gives: how RBI writes it, and what a plain line may write for it. */
    enum Direction {
        MUST_NOT("shall not|must not|should not|may not|shall in no case|shall never|cannot",
                "must not|may not|cannot|can not|can't|should not|shall not|not allowed|not permitted|prohibited|forbidden|barred|never"
                        + "|\\bno\\b|do not|don't|does not|is not to|are not to|not to|nor|avoid|refrain|without"),
        FLOOR("not less than|no less than|at least|minimum of|a minimum|shall not be less than|not lower than|not below",
                "at least|minimum|not less than|no less than|or more|not below|not lower than|floor"),
        CEILING("not more than|no more than|not exceeding|shall not exceed|should not exceed|must not exceed|at most|up to(?! date)|maximum of|a maximum|not above",
                "at most|maximum|up to|upto|not more than|no more than|not exceed|cannot exceed|must not exceed|or less|cap|capped|limit|within|ceiling|not above"),
        NOTWITHSTANDING("notwithstanding", "notwithstanding|despite|regardless|even if|even though|override|overrides|in spite|whatever"),
        CONDITION("provided that|provided further that|provided also that|subject to|except|unless",
                "\\bif\\b|unless|except|provided|subject to|only if|\\bwhere\\b|\\bwhen\\b|as long as|so long as|other than|exempt|but\\b"),
        ONLY("\\bonly\\b", "\\bonly\\b|solely|exclusively|limited to|just\\b"),
        MUST("shall|must|should|is required to|are required to",
                "must|has to|have to|is required|are required|required to|needs to|need to|shall|should|is to|are to|obliged|mandatory|ensure"),
        MAY("may", "\\bmay\\b|\\bcan\\b|allowed|permitted|is free to|are free to|option|optional|discretion|at its choice|able to");

        final Pattern rbi;
        final Pattern plain;

        Direction(String rbi, String plain) {
            this.rbi = Pattern.compile("\\b(?:" + rbi + ")\\b", Pattern.CASE_INSENSITIVE);
            this.plain = Pattern.compile("\\b(?:" + plain + ")(?![\\p{L}])", Pattern.CASE_INSENSITIVE);
        }
    }

    /**
     * Words that soften a must into a may in a plain line. "can" and "allowed" are left out here because plain lines use
     * them for other parts of a duty ("the deputy can act in the meantime"); in the title, which is the instruction
     * itself, every may word counts.
     */
    private static final Pattern SOFTENER = Pattern.compile(
            "\\b(?:may(?!\\s+not)|optional(?:ly)?|at (?:its|their) discretion|is free to|are free to|need not|not required to|not obliged)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern BARE_MAY = Pattern.compile("\\bmay\\b(?!\\s+not)", Pattern.CASE_INSENSITIVE);

    /** "shall not be less than" is a floor, not a prohibition; "shall not exceed" is a ceiling. */
    private static final Pattern NEGATED_LIMIT = Pattern.compile(
            "\\b(?:shall|should|must|may)\\s+not\\s+(?:be\\s+)?(?:less|lower|fewer|below|more|higher|greater|above|exceed)", Pattern.CASE_INSENSITIVE);

    /**
     * The directions a plain line gives (MUST_NOT, FLOOR, CEILING, NOTWITHSTANDING, CONDITION, ONLY, MUST, MAY), read
     * with the plain-line words: for telling whether an editor's change changes a meaning word.
     */
    public static Set<String> directions(String line) {
        if (line == null || line.isBlank()) return Set.of();
        Set<String> out = new TreeSet<>();
        for (Direction d : Direction.values()) if (d.plain.matcher(line).find()) out.add(d.name());
        return out;
    }

    /**
     * @param rbiSentence the quoted sentence, with its proviso; null or blank gives NO_SOURCE
     * @param aiLine      the duty's title and plain line together
     */
    public static Result check(String rbiSentence, String aiLine) {
        return check(rbiSentence, null, aiLine);
    }

    /** {@link #check}, with the title apart so that any may word in it counts as softening a "shall". */
    public static Result check(String rbiSentence, String title, String plain) {
        String aiLine = title == null ? Objects.toString(plain, "") : title + ". " + Objects.toString(plain, "");
        boolean softened = title != null && Direction.MAY.plain.matcher(title).find() || SOFTENER.matcher(aiLine).find();
        return check(rbiSentence, aiLine, softened);
    }

    private static Result check(String rbiSentence, String aiLine, boolean softened) {
        if (rbiSentence == null || rbiSentence.isBlank()) return new Result(Status.NO_SOURCE, List.of(), List.of());
        String rbi = rbiSentence.replace('\u00a0', ' ');
        String ai = Objects.toString(aiLine, "");
        List<String> found = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        boolean[] used = new boolean[rbi.length()];
        // When RBI's sentence itself says "may" somewhere, a "may" or "can" in the line may be that one, not a softened "shall".
        boolean rbiSaysMay = BARE_MAY.matcher(rbi).find();
        // "shall not exceed" and "shall not be less than" set a limit, so they are read as one before "shall not".
        Matcher limit = NEGATED_LIMIT.matcher(rbi);
        while (limit.find()) {
            String w = limit.group().toLowerCase(Locale.ROOT);
            Direction d = w.matches(".*(less|lower|fewer|below)$") ? Direction.FLOOR : Direction.CEILING;
            mark(used, limit.start(), limit.end());
            note(found, problems, d, w.replaceAll("\\s+", " "), ai, rbiSaysMay, softened);
        }
        for (Direction d : Direction.values()) {
            Matcher m = d.rbi.matcher(rbi);
            while (m.find()) {
                if (taken(used, m.start(), m.end())) continue;
                mark(used, m.start(), m.end());
                note(found, problems, d, m.group().toLowerCase(Locale.ROOT).replaceAll("\\s+", " "), ai, rbiSaysMay, softened);
            }
        }
        return new Result(problems.isEmpty() ? Status.PASS : Status.FAIL, List.copyOf(found), List.copyOf(new LinkedHashSet<>(problems)));
    }

    private static void note(List<String> found, List<String> problems, Direction d, String word, String ai, boolean rbiSaysMay,
                             boolean softened) {
        if (!found.contains(word)) found.add(word);
        String problem = problem(d, word, ai, rbiSaysMay, softened);
        if (problem != null) problems.add(problem);
    }

    /** Null when the line keeps the word's direction, else what went wrong. */
    static String problem(Direction d, String word, String ai, boolean rbiSaysMay, boolean softened) {
        boolean keeps = d.plain.matcher(ai).find();
        switch (d) {
            case MUST -> {
                // A duty's title is an instruction, so "shall" is kept unless the line softens it and never says "must".
                if (!rbiSaysMay && softened && !keeps) return "Meaning flipped: " + word + " became may";
                return null;
            }
            case MAY -> {
                if (keeps) return null;
                if (Direction.MUST.plain.matcher(ai).find()) return "Meaning flipped: may became must";
                return "Meaning word dropped: may";
            }
            case MUST_NOT -> {
                return keeps ? null : "Meaning word dropped: " + word;
            }
            default -> {
                return keeps ? null : "Meaning word dropped: " + word;
            }
        }
    }

    private static void mark(boolean[] used, int from, int to) {
        for (int i = from; i < to; i++) used[i] = true;
    }

    private static boolean taken(boolean[] used, int from, int to) {
        for (int i = from; i < to; i++) if (used[i]) return true;
        return false;
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(38)
    public static final class Description extends PartDescription {
        public Description() {
            super("meaning-words", "Meaning words check",
                    "Simplify with AI, the morning trust check and the re-anchor job: every AI duty with a quoted sentence.",
                    List.of(
                            "These words in RBI's quoted sentence (and its proviso) must keep their direction in the duty's title and plain line: shall, shall not, may, must, must not, should, should not, not less than, not more than, at least, at most, up to, notwithstanding, subject to, provided that, except, unless, only.",
                            "\"shall not\", \"must not\", \"should not\" and \"may not\" need a must not, may not, cannot, never, no, prohibited or the like.",
                            "\"shall not exceed\" is read as a ceiling and \"shall not be less than\" as a floor, not as a prohibition.",
                            "\"not less than\" and \"at least\" need at least, minimum or \"or more\"; \"not more than\", \"at most\" and \"up to\" need at most, maximum, up to, a limit or within.",
                            "\"provided that\", \"subject to\", \"except\" and \"unless\" need any condition word: if, unless, except, provided, subject to, only if, where.",
                            "\"may\" needs may, can, allowed or permitted. A \"may\" turned into a must fails.",
                            "\"shall\", \"must\" and \"should\" pass when the line says must, has to or is required, or simply gives the instruction. A \"shall\" softened into a may always fails, unless RBI's sentence itself also says \"may\": a may, can or allowed in the title, or a may, optional, at its discretion or need not in the plain line.",
                            "\"up to date\" is not a ceiling."),
                    List.of(
                            "It reads words, not grammar: a \"not\" elsewhere in the line can stand for a \"shall not\" it never meant.",
                            "A plain line that gives an instruction is taken to keep \"shall\", even when it softens it in other words.",
                            "When the duty has no quoted sentence, the check can't run."));
        }
    }
}
