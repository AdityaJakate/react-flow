package com.eqomply.rbisimplify.amendment;

import java.util.Locale;

/**
 * One change an amendment makes to its parent's text, as {@link AmendmentGrammar} read it from RBI's wording.
 *
 * @param target   the paragraph it acts on, as RBI cites it ("5.2", "Ch IV 2", "3(b)"); for an insert, the one the new
 *                 text goes after
 * @param part     the part of that paragraph, or null for the whole: "clause (b)", "sub-clause (ii) of clause (a)",
 *                 "sub-paragraph (3)", "proviso", "second proviso", "Explanation", "Explanation 1"
 * @param oldWords the words replaced, deleted, or (for an insert of words) the words the new ones go next to
 * @param newWords the words put in
 * @param before   for an insert of words: before {@code oldWords} rather than after
 * @param newNo    for a new paragraph: its number ("8A")
 * @param newText  for a substituted or inserted paragraph or part: its whole new text, as RBI prints it
 * @param sentence RBI's instruction itself
 */
public record AmendmentOperation(Kind kind, String target, String part, String oldWords, String newWords, boolean before,
                                 String newNo, String newText, String sentence) {

    public enum Kind {
        SUBSTITUTE_WORDS, INSERT_WORDS, DELETE_WORDS, SUBSTITUTE_PART, INSERT_PARAGRAPH, INSERT_PART, DELETE_PART,
        /** It reads like an instruction to change the text, but the grammar can't read it: it always fails. */
        UNREAD;

        public String value() { return name().toLowerCase(Locale.ROOT); }
    }

    static AmendmentOperation unread(String sentence) {
        return new AmendmentOperation(Kind.UNREAD, null, null, null, null, false, null, null, sentence);
    }

    /** The operation in plain words, for the admin page: "In para 5.2, replace 'fifteen days' with 'seven days'." */
    public String words() {
        String para = target == null ? "the paragraph" : "para " + target;
        String in = "In " + para + (part == null ? "" : ", " + part) + ": ";
        return switch (kind) {
            case SUBSTITUTE_WORDS -> in + "replace '" + cut(oldWords) + "' with '" + cut(newWords) + "'.";
            case INSERT_WORDS -> oldWords == null ? in + "add '" + cut(newWords) + "' at the end."
                    : in + "insert '" + cut(newWords) + "' " + (before ? "before" : "after") + " '" + cut(oldWords) + "'.";
            case DELETE_WORDS -> in + "delete '" + cut(oldWords) + "'.";
            case SUBSTITUTE_PART -> part == null ? "Replace " + para + " with new text." : in + "replace the " + part + " with new text.";
            case INSERT_PARAGRAPH -> "Insert para " + (newNo == null ? "(no number given)" : newNo) + " after " + para + ".";
            case INSERT_PART -> part == null ? in + "add new text at the end." : in + "insert new text after the " + part + ".";
            case DELETE_PART -> part == null ? "Delete " + para + "." : in + "delete the " + part + ".";
            case UNREAD -> "Couldn't read: " + cut(sentence);
        };
    }

    private static String cut(String s) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").strip();
        return t.length() <= 120 ? t : t.substring(0, 119) + "…";
    }
}
