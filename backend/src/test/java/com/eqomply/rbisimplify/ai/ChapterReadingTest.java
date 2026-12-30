package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.document.Chapter;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.Paragraph;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** C1: which chapters are preliminary, how a document is cut into parts, and how the parts' answers are put together. */
class ChapterReadingTest {

    static Document doc(String... chaptersAndParas) {
        Document d = new Document();
        d.code = "md-parts";
        d.docType = "Master Direction";
        d.title = "Parts";
        d.issuedOn = LocalDate.of(2026, 12, 1);
        Chapter c = null;
        int ci = 0, pi = 0;
        for (String s : chaptersAndParas) {
            if (s.startsWith("#")) {
                c = new Chapter();
                c.document = d; c.code = "c" + (++ci); c.name = s.substring(1); c.sortOrder = ci;
                d.chapters.add(c);
                pi = 0;
                continue;
            }
            String[] np = s.split("=", 2);
            Paragraph p = new Paragraph();
            p.chapter = c; p.document = d; p.no = np[0]; p.body = np[1]; p.sortOrder = ++pi;
            c.paragraphs.add(p);
        }
        return d;
    }

    @Test
    void theFirstChapterAndChaptersNamedPreliminaryOrDefinitionsArePreliminary() {
        assertTrue(ChapterReading.preliminary(0, "Chapter I: Scope"));
        assertTrue(ChapterReading.preliminary(1, "Chapter II: Definitions"));
        assertTrue(ChapterReading.preliminary(3, "Chapter IV - Preliminary"));
        assertTrue(ChapterReading.preliminary(2, "Introduction"));
        assertFalse(ChapterReading.preliminary(1, "Chapter II: Fraud reporting"));
        assertFalse(ChapterReading.preliminary(1, null));
    }

    @Test
    void aShortOneChapterDocumentIsReadWhole() {
        ChapterReading.Plan plan = ChapterReading.plan(doc("#Chapter I", "1=Banks shall report frauds."), 60_000);
        assertFalse(plan.inParts());
        assertEquals(1, plan.calls());
        assertEquals(AiSimplifyService.prompt(doc("#Chapter I", "1=Banks shall report frauds.")), plan.whole());
    }

    @Test
    void eachChapterIsAPartAndEveryPartStartsWithTheSamePreliminaryText() {
        Document d = doc("#Chapter I: Preliminary", "1=These Directions shall come into force at once.", "2=In these Directions, 'fraud' means a deliberate act.",
                "#Chapter II: Reporting", "3=Banks shall report frauds within 14 days.",
                "#Chapter III: Definitions", "4=A 'borrower' is a person who takes a loan.",
                "#Chapter IV: Records", "5=Banks shall keep records for ten years.");
        d.preamble = "In exercise of the powers conferred by section 35A ...";
        ChapterReading.Plan plan = ChapterReading.plan(d, 60_000);
        assertTrue(plan.inParts());
        assertEquals(List.of("Preliminary", "Chapter II: Reporting", "Chapter IV: Records"), plan.parts().stream().map(ChapterReading.Part::label).toList());
        assertTrue(plan.parts().get(0).preliminary());
        assertTrue(plan.parts().get(0).text().contains("[Para 4]"), "a chapter named Definitions is preliminary wherever it is");
        List<String> prompts = plan.prompts();
        assertEquals(3, prompts.size());
        String prefix = plan.prefix();
        for (String p : prompts) assertTrue(p.startsWith(prefix), "the same leading text every time");
        assertTrue(prefix.contains("<preliminary_text>") && prefix.contains("[Para Intro]") && prefix.contains("[Para 2]"));
        assertFalse(prefix.contains("[Para 3]"));
        assertTrue(prompts.get(1).contains("[Para 3]") && !prompts.get(1).contains("[Para 5]"));
        assertTrue(prompts.get(1).contains("part 2 of 3"));
        assertTrue(prompts.get(0).contains("3 to 6 sentences") && prompts.get(2).contains("at most 2 sentences"));
        assertEquals(64, plan.inputSha().length());
        assertNotEquals(plan.inputSha(), ChapterReading.plan(doc("#Chapter I", "1=x shall y."), 60_000).inputSha());
    }

    @Test
    void aLongChapterIsCutBetweenParagraphs() {
        String body = "Banks shall do this. ".repeat(40); // about 840 characters
        Document d = doc("#Chapter I: Text", "1=" + body, "2=" + body, "3=" + body);
        ChapterReading.Plan plan = ChapterReading.plan(d, 1000);
        assertTrue(plan.inParts(), "one chapter over the part size");
        assertEquals(3, plan.calls());
        assertEquals("Chapter I: Text (part 1 of 3)", plan.parts().get(0).label());
        assertTrue(plan.parts().get(1).text().contains("[Para 2]") && !plan.parts().get(1).text().contains("[Para 1]"));
    }

    @Test
    void thePartsAnswersArePutTogether() {
        AiResult.Duty a = new AiResult.Duty("Report frauds", "p", List.of("3"), "", "return", List.of());
        AiResult.Duty again = new AiResult.Duty("Report frauds", "other words", List.of("3"), "", "return", List.of());
        AiResult.Duty b = new AiResult.Duty("Keep records", "p", List.of("5"), "", "records", List.of());
        AiResult first = new AiResult(AiResult.uncited("It is about frauds.", "It covers banks."), "",
                List.of(a), List.of(new AiResult.Consequence("Penalty under section 47A.", List.of("2"))));
        AiResult second = new AiResult(AiResult.uncited("It asks for records.", "Ignored."), "It replaces the 2016 directions.",
                List.of(again, b), List.of(new AiResult.Consequence("Penalty under section 47A.", List.of("5"))));
        AiResult merged = ChapterReading.merge(List.of(first, second));
        assertEquals(List.of("It is about frauds.", "It covers banks.", "It asks for records."), merged.summary().stream().map(AiResult.SummaryLine::text).toList());
        assertEquals("It replaces the 2016 directions.", merged.whatChanged());
        assertEquals(1, merged.penalties().size());
        assertEquals(List.of("Report frauds", "Keep records"), merged.obligations().stream().map(AiResult.Duty::title).toList());
    }
}
