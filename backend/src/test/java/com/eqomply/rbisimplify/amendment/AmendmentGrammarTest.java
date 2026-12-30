package com.eqomply.rbisimplify.amendment;

import com.eqomply.rbisimplify.amendment.AmendmentOperation.Kind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * RBI's amendment wordings. TEST DATA: every sentence below was written for these tests in the style of RBI's
 * amendment notifications; none is quoted from a real RBI document.
 */
class AmendmentGrammarTest {

    private static AmendmentOperation only(String text) {
        List<AmendmentOperation> ops = AmendmentGrammar.parse(text);
        assertEquals(1, ops.size(), "one operation in: " + text + " -> " + ops);
        return ops.get(0);
    }

    // ---------- words ----------

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "In paragraph 5.2, for the words “fifteen days”, the words “seven days” shall be substituted.|5.2|fifteen days|seven days",
            "In paragraph 5.2 of the Master Direction, for the words \"fifteen days\" the words \"seven days\" shall be substituted.|5.2|fifteen days|seven days",
            "In para 12, for the figures “10”, the figures “25” shall be substituted.|12|10|25",
            "In paragraph 3(b), for the expression ‘Board of Directors’, the expression ‘Board’ shall be substituted.|3(b)|Board of Directors|Board",
            "In paragraph 7.1, the words “Chief Compliance Officer” shall be substituted by the words “Chief Risk Officer”.|7.1|Chief Compliance Officer|Chief Risk Officer",
            "In paragraph 7.1, the words “Chief Compliance Officer” shall be replaced with “Chief Risk Officer”.|7.1|Chief Compliance Officer|Chief Risk Officer",
            "In paragraph 10A, for the words and figures “Rs. 5 crore”, the words and figures “Rs. 10 crore” shall stand substituted.|10A|Rs. 5 crore|Rs. 10 crore",
            "In paragraph 9, for the words “quarterly” wherever they occur, the words “monthly” shall be substituted.|9|quarterly|monthly",
            "In paragraph 2 of Chapter IV, for the words “sixty days”, the words “thirty days” shall be substituted.|Ch IV 2|sixty days|thirty days",
    })
    void substitutesWords(String text, String target, String oldWords, String newWords) {
        AmendmentOperation op = only(text);
        assertEquals(Kind.SUBSTITUTE_WORDS, op.kind());
        assertEquals(target, op.target());
        assertEquals(oldWords, op.oldWords());
        assertEquals(newWords, op.newWords());
        assertNull(op.part());
    }

    @Test
    void substitutesWordsInAClause() {
        AmendmentOperation op = only("In paragraph 5.2, in clause (b), for the words “one month”, the words “two weeks” shall be substituted.");
        assertEquals(Kind.SUBSTITUTE_WORDS, op.kind());
        assertEquals("5.2", op.target());
        assertEquals("clause (b)", op.part());
        AmendmentOperation sub = only("In sub-clause (ii) of clause (a) of paragraph 10, for the word “shall”, the word “may” shall be substituted.");
        assertEquals("10", sub.target());
        assertEquals("sub-clause (ii) of clause (a)", sub.part());
        assertEquals("shall", sub.oldWords());
    }

    @Test
    void insertsWords() {
        AmendmentOperation after = only("In paragraph 4.3, after the words “its Board”, the words “or a committee of the Board” shall be inserted.");
        assertEquals(Kind.INSERT_WORDS, after.kind());
        assertEquals("its Board", after.oldWords());
        assertEquals("or a committee of the Board", after.newWords());
        assertFalse(after.before());
        AmendmentOperation before = only("In paragraph 4.3, before the words “every year”, the word “once” shall be inserted.");
        assertTrue(before.before());
        AmendmentOperation other = only("In paragraph 6, the words “in writing” shall be inserted after the words “inform the customer”.");
        assertEquals("inform the customer", other.oldWords());
        assertEquals("in writing", other.newWords());
        AmendmentOperation end = only("In paragraph 8, at the end, the words “and to the Board” shall be added.");
        assertNull(end.oldWords());
        assertEquals("and to the Board", end.newWords());
    }

    @Test
    void deletesWords() {
        AmendmentOperation op = only("In paragraph 11.2, the words “or a director” shall be deleted.");
        assertEquals(Kind.DELETE_WORDS, op.kind());
        assertEquals("11.2", op.target());
        assertEquals("or a director", op.oldWords());
        assertEquals(Kind.DELETE_WORDS, only("In paragraph 11.2, the words “, if any,” shall be omitted.").kind());
    }

    // ---------- paragraphs and parts ----------

    @Test
    void substitutesAParagraphWithQuotedText() {
        AmendmentOperation op = only("The existing paragraph 7 shall be substituted by the following:\n“7. Every NBFC shall report frauds to the Reserve Bank within seven days of detection.”");
        assertEquals(Kind.SUBSTITUTE_PART, op.kind());
        assertEquals("7", op.target());
        assertNull(op.part());
        assertEquals("7. Every NBFC shall report frauds to the Reserve Bank within seven days of detection.", op.newText());
        AmendmentOperation other = only("For paragraph 7, the following paragraph shall be substituted, namely:- “7. The Board shall review the policy annually.”");
        assertEquals("7", other.target());
        assertEquals(Kind.SUBSTITUTE_PART, other.kind());
        AmendmentOperation readAs = only("Paragraph 7 shall be read as “7. The Board shall review the policy every year.”");
        assertEquals(Kind.SUBSTITUTE_PART, readAs.kind());
    }

    @Test
    void substitutesAParagraphWithUnquotedLines() {
        List<AmendmentOperation> ops = AmendmentGrammar.parse("""
                2. Paragraph 7 of the Directions shall be substituted with the following:
                7. Every NBFC shall report frauds to the Reserve Bank within seven days of detection.
                3. In paragraph 8, the words “or a director” shall be deleted.
                """);
        assertEquals(2, ops.size(), ops.toString());
        assertEquals(Kind.SUBSTITUTE_PART, ops.get(0).kind());
        assertEquals("7. Every NBFC shall report frauds to the Reserve Bank within seven days of detection.", ops.get(0).newText());
        assertEquals(Kind.DELETE_WORDS, ops.get(1).kind());
        assertEquals("8", ops.get(1).target());
    }

    @Test
    void substitutesAClause() {
        AmendmentOperation op = only("In paragraph 5.2, clause (b) shall be substituted by the following:\n“(b) report it to the Board within a month;”");
        assertEquals(Kind.SUBSTITUTE_PART, op.kind());
        assertEquals("5.2", op.target());
        assertEquals("clause (b)", op.part());
        assertEquals("(b) report it to the Board within a month;", op.newText());
        AmendmentOperation proviso = only("In paragraph 6, for the existing proviso, the following proviso shall be substituted, namely: “Provided that a Base Layer NBFC may do so once a year.”");
        assertEquals("proviso", proviso.part());
        assertEquals(Kind.SUBSTITUTE_PART, proviso.kind());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "After paragraph 8, the following paragraph 8A shall be inserted: “8A. Every NBFC shall keep a register of complaints.”|8|8A",
            "After paragraph 8 of the Directions, the following new paragraph shall be inserted, namely:- “8A. Every NBFC shall keep a register of complaints.”|8|8A",
            "The following shall be inserted as paragraph 8A after paragraph 8: “8A. Every NBFC shall keep a register of complaints.”|8|8A",
            "A new paragraph 8A shall be inserted after paragraph 8, namely: “8A. Every NBFC shall keep a register of complaints.”|8|8A",
    })
    void insertsAParagraph(String text, String after, String no) {
        AmendmentOperation op = only(text);
        assertEquals(Kind.INSERT_PARAGRAPH, op.kind());
        assertEquals(after, op.target());
        assertEquals(no, op.newNo());
        assertTrue(op.newText().contains("register of complaints"));
    }

    @Test
    void insertsTwoParagraphsInOneInstruction() {
        List<AmendmentOperation> ops = AmendmentGrammar.parse("After paragraph 8, the following paragraphs shall be inserted: “8A. Every NBFC shall keep a register.” “8B. The register shall be shown to the Reserve Bank on request.”");
        assertEquals(2, ops.size(), ops.toString());
        assertEquals("8", ops.get(0).target());
        assertEquals("8A", ops.get(0).newNo());
        assertEquals("8A", ops.get(1).target(), "the second goes after the first");
        assertEquals("8B", ops.get(1).newNo());
    }

    @Test
    void insertsParts() {
        AmendmentOperation clause = only("In paragraph 5.2, after clause (b), the following clause shall be inserted: “(ba) inform the customer in writing;”");
        assertEquals(Kind.INSERT_PART, clause.kind());
        assertEquals("5.2", clause.target());
        assertEquals("clause (b)", clause.part());
        AmendmentOperation proviso = only("In paragraph 6, the following proviso shall be added at the end, namely: “Provided further that this shall not apply to Government owned NBFCs.”");
        assertEquals(Kind.INSERT_PART, proviso.kind());
        assertEquals("6", proviso.target());
        assertNull(proviso.part(), "at the end");
        AmendmentOperation end = only("At the end of paragraph 9, the following Explanation shall be added: “Explanation: A day means a working day.”");
        assertEquals("9", end.target());
        assertEquals(Kind.INSERT_PART, end.kind());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Paragraph 9 shall be deleted.|9|",
            "Paragraph 9 of the Master Direction shall be omitted.|9|",
            "Paragraph 9 shall stand deleted.|9|",
            "The existing paragraph 9.1 is hereby withdrawn.|9.1|",
            "In paragraph 6, the proviso shall be deleted.|6|proviso",
            "In paragraph 6, the second proviso shall be omitted.|6|second proviso",
            "Clause (c) of paragraph 5.2 shall be deleted.|5.2|clause (c)",
            "In paragraph 7, Explanation 1 shall be omitted.|7|Explanation 1",
            "In paragraph 4.1, sub-paragraph (iii) shall be deleted.|4.1|sub-paragraph (iii)",
    })
    void deletes(String text, String target, String part) {
        AmendmentOperation op = only(text);
        assertEquals(Kind.DELETE_PART, op.kind());
        assertEquals(target, op.target());
        assertEquals(part == null || part.isBlank() ? null : part, op.part());
    }

    @Test
    void deletesSeveralParagraphs() {
        List<AmendmentOperation> ops = AmendmentGrammar.parse("Paragraphs 9 and 10 shall be deleted.");
        assertEquals(List.of("9", "10"), ops.stream().map(AmendmentOperation::target).toList());
        assertEquals(List.of("11", "12", "13"), AmendmentGrammar.parse("Paragraphs 11 to 13 shall be omitted.").stream()
                .map(AmendmentOperation::target).toList());
    }

    // ---------- lists and context ----------

    @Test
    void readsAListUnderOneLeadIn() {
        List<AmendmentOperation> ops = AmendmentGrammar.parse("""
                2. In paragraph 5 of the Master Direction - Fraud Risk Management Directions, 2024 (TEST DATA), -
                (a) for the words “fifteen days”, the words “seven days” shall be substituted;
                (b) sub-paragraph (iii) shall be deleted;
                (c) after sub-paragraph (iv), the following sub-paragraph shall be inserted, namely:- “(v) keep the record for eight years.”
                3. Paragraph 9 shall be deleted.
                """);
        assertEquals(4, ops.size(), ops.toString());
        assertEquals(Kind.SUBSTITUTE_WORDS, ops.get(0).kind());
        assertEquals("5", ops.get(0).target());
        assertEquals(Kind.DELETE_PART, ops.get(1).kind());
        assertEquals("5", ops.get(1).target());
        assertEquals("sub-paragraph (iii)", ops.get(1).part());
        assertEquals(Kind.INSERT_PART, ops.get(2).kind());
        assertEquals("sub-paragraph (iv)", ops.get(2).part());
        assertEquals("5", ops.get(2).target());
        assertEquals("9", ops.get(3).target());
    }

    @Test
    void readsAnInlineList() {
        List<AmendmentOperation> ops = AmendmentGrammar.parse("In the Directions, (i) in paragraph 3, for the word “shall”, the word “may” shall be substituted; "
                + "(ii) in paragraph 4, the words “in writing” shall be deleted; and (iii) paragraph 6 shall be omitted.");
        assertEquals(List.of(Kind.SUBSTITUTE_WORDS, Kind.DELETE_WORDS, Kind.DELETE_PART), ops.stream().map(AmendmentOperation::kind).toList());
        assertEquals(List.of("3", "4", "6"), ops.stream().map(AmendmentOperation::target).toList());
    }

    // ---------- what isn't an instruction, and what can't be read ----------

    @Test
    void quotedTextIsNeverAnInstruction() {
        List<AmendmentOperation> ops = AmendmentGrammar.parse("After paragraph 8, the following paragraph 8A shall be inserted: "
                + "“8A. The register shall be deleted after eight years; any entry shall be substituted only with the Board's approval.”");
        assertEquals(1, ops.size(), ops.toString());
        assertEquals(Kind.INSERT_PARAGRAPH, ops.get(0).kind());
    }

    @Test
    void ordinaryTextGivesNoOperation() {
        assertEquals(List.of(), AmendmentGrammar.parse("""
                RBI/2026-27/99 DoR.FIN.REC.12/03.10.001/2026-27 (TEST DATA)
                All Non-Banking Financial Companies
                Madam / Dear Sir,
                Please refer to paragraph 5 of the Master Direction. It has been decided to revise the limit.
                These amendments shall come into force with immediate effect.
                Yours faithfully,
                """));
    }

    @Test
    void wordingItCantReadIsKeptAsUnread() {
        List<AmendmentOperation> ops = AmendmentGrammar.parse("Paragraphs 12 to 15 shall be renumbered as paragraphs 13 to 16.");
        assertEquals(1, ops.size());
        assertEquals(Kind.UNREAD, ops.get(0).kind());
        assertTrue(ops.get(0).sentence().contains("renumbered"));
        List<AmendmentOperation> odd = AmendmentGrammar.parse("In paragraph 4, the table shall be substituted suitably.");
        assertEquals(Kind.UNREAD, odd.get(0).kind(), "a substitution with no new text and no words");
    }

    @Test
    void apostrophesAreNotQuotes() {
        AmendmentOperation op = only("In paragraph 3, for the words “the NBFC’s Board”, the words “the NBFC’s Audit Committee” shall be substituted.");
        assertEquals("the NBFC’s Board", op.oldWords());
        assertEquals("the NBFC’s Audit Committee", op.newWords());
    }

    @Test
    void withoutQuotesBlanksTheNewText() {
        String t = AmendmentGrammar.withoutQuotes("These shall come into force on “April 1, 2027” as quoted, but in effect from July 1, 2027.");
        assertFalse(t.contains("April"));
        assertTrue(t.contains("July 1, 2027"));
    }

    @Test
    void wordsSayWhatAnOperationDoes() {
        assertEquals("In para 5.2: replace 'fifteen days' with 'seven days'.",
                only("In paragraph 5.2, for the words “fifteen days”, the words “seven days” shall be substituted.").words());
        assertEquals("Delete para 9.", only("Paragraph 9 shall be deleted.").words());
        assertEquals("Insert para 8A after para 8.", only("After paragraph 8, the following paragraph 8A shall be inserted: “8A. Text.”").words());
        assertEquals("In para 6, proviso: delete the proviso.", only("In paragraph 6, the proviso shall be deleted.").words());
    }
    // ---------- review fixes: never act on a paragraph the instruction doesn't name ----------

    @Test
    void anAnnexParagraphIsNeverTheMainTextsParagraph() {
        AmendmentOperation op = only("In paragraph 2 of Annex I, for the words “every year”, the words “every quarter” shall be substituted.");
        assertEquals("Annex I/2", op.target());
        assertEquals("Appendix A/4", only("In paragraph 4 of Appendix A, the words “in duplicate” shall be deleted.").target());
    }

    @Test
    void aParagraphOfAPartOrScheduleIsNotGuessed() {
        assertEquals(Kind.UNREAD, only("In paragraph 3 of Part B, for the words “ten days”, the words “seven days” shall be substituted.").kind());
        List<AmendmentOperation> list = AmendmentGrammar.parse("""
                In paragraph 3 of Schedule II, -
                (a) for the words “ten days”, the words “seven days” shall be substituted;
                (b) the words “in writing” shall be deleted.""");
        assertEquals(List.of(Kind.UNREAD, Kind.UNREAD), list.stream().map(AmendmentOperation::kind).toList());
    }

    @Test
    void aNewNumberedItemStartsAfresh() {
        List<AmendmentOperation> ops = AmendmentGrammar.parse("""
                2. In paragraph 5, for the words “fifteen days”, the words “seven days” shall be substituted.
                3. For the words “the Board”, the words “the Audit Committee” shall be substituted.""");
        assertEquals(2, ops.size());
        assertEquals("5", ops.get(0).target());
        assertNull(ops.get(1).target(), "item 3 names no paragraph, and item 2's isn't carried over");
    }

    @Test
    void wordsChangedAcrossTheDirectionsNameNoOneParagraph() {
        List<AmendmentOperation> ops = AmendmentGrammar.parse("""
                In paragraph 4, the words “in writing” shall be deleted.
                For the words “Chief Compliance Officer” wherever they occur in these Directions, the words “Chief Risk Officer” shall be substituted.""");
        assertEquals(2, ops.size());
        assertEquals("4", ops.get(0).target());
        assertNull(ops.get(1).target());
    }
}
