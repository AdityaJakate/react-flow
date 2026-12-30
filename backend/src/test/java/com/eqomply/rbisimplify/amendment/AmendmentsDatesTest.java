package com.eqomply.rbisimplify.amendment;

import com.eqomply.rbisimplify.document.Chapter;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.Paragraph;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/** The day an amendment takes effect, and its text as the grammar reads it. TEST DATA: sentences written for this test. */
class AmendmentsDatesTest {
    static final LocalDate ISSUED = LocalDate.of(2026, 6, 1);

    static Document amendment(LocalDate effectiveOn) {
        Document d = new Document();
        d.issuedOn = ISSUED;
        d.effectiveOn = effectiveOn;
        return d;
    }

    @Test
    void theCommencementSentenceOutsideTheQuotesGivesTheDay() {
        assertEquals(LocalDate.of(2027, 4, 1), Amendments.effectiveOn(amendment(ISSUED),
                "In paragraph 5, for the words “fifteen days”, the words “seven days” shall be substituted.\n"
                        + "These amendments shall come into force from April 1, 2027."));
        assertEquals(ISSUED, Amendments.effectiveOn(amendment(null), "These amendments shall come into force with immediate effect."));
        assertEquals(LocalDate.of(2026, 7, 1), Amendments.effectiveOn(amendment(LocalDate.of(2026, 7, 1)),
                "After paragraph 8, the following paragraph 8A shall be inserted: “8A. This paragraph shall come into force on January 1, 2030.”"),
                "a date inside the new text is the new paragraph's, not the amendment's");
        assertNull(Amendments.effectiveOn(amendment(ISSUED), "These amendments shall come into force on such date as may be notified by the Reserve Bank."));
        assertEquals(ISSUED, Amendments.effectiveOn(amendment(null), "Paragraph 9 shall be deleted."), "no sentence: the issue date");
    }

    @Test
    void theTextKeepsEachParagraphsNumber() {
        Document d = amendment(ISSUED);
        d.preamble = "In exercise of the powers conferred, the Reserve Bank amends the Directions as follows.";
        Chapter c = new Chapter();
        c.document = d;
        for (String[] p : new String[][]{{"2", "In paragraph 5, the words “or a director” shall be deleted."}, {"8A", "Every NBFC shall keep a register."},
                {"Annex I", "A table."}}) {
            Paragraph x = new Paragraph();
            x.no = p[0]; x.body = p[1]; x.chapter = c; x.document = d;
            c.paragraphs.add(x);
        }
        d.chapters.add(c);
        assertEquals("""
                In exercise of the powers conferred, the Reserve Bank amends the Directions as follows.
                2. In paragraph 5, the words “or a director” shall be deleted.
                8A. Every NBFC shall keep a register.
                A table.
                """, Amendments.textOf(d));
    }
}
