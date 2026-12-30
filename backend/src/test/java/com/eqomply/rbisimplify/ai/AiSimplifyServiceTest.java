package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.ingest.rbi.RbiImportProperties;
import com.eqomply.rbisimplify.ingest.rbi.RbiImportService;
import com.eqomply.rbisimplify.ingest.rbi.RbiPageParser;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.ClassifiedBy;
import com.eqomply.rbisimplify.obligation.DueKind;
import com.eqomply.rbisimplify.obligation.DutyType;
import com.eqomply.rbisimplify.obligation.ObligationChangeLog;
import com.eqomply.rbisimplify.obligation.ObligationRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiSimplifyServiceTest {

    /** A document loaded the same way the RBI import loads it, from the saved copy of RBI's page. */
    private static Document loaded() throws Exception {
        try (InputStream in = AiSimplifyServiceTest.class.getResourceAsStream("/rbi/md-13729-part.html")) {
            RbiPageParser.Page page = RbiPageParser.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8), "https://www.rbi.org.in/Scripts/");
            Document d = new Document();
            d.code = "md-13729";
            d.docType = "Master Direction";
            d.title = page.title();
            d.issuedOn = LocalDate.of(2026, 11, 28);
            d.applicabilityFrom = "pending";
            new RbiImportService(null, null, null, new RbiImportProperties(), null, null).store(d, page);
            return d;
        }
    }

    @Test
    void promptLabelsEveryParagraph() throws Exception {
        String p = AiSimplifyService.prompt(loaded());
        assertNotNull(p);
        assertTrue(p.contains("[Para Intro]"));
        assertTrue(p.contains("[Para 1]"));
        assertTrue(p.contains("[Para 11]"));
        assertTrue(p.contains("<document_text>"));
    }

    @Test
    void editorTextIsLeftAlone() {
        Document d = new Document();
        d.summary.add("Written by an editor");
        assertNull(AiSimplifyService.prompt(d));
    }

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-26T06:00:00Z"), ZoneId.of("Asia/Kolkata"));

    /** A service whose obligations are saved to a mock, with the change log mocked too. */
    private static AiSimplifyService service(ObligationRepository repo) {
        return new AiSimplifyService(null, new AiObligationSync(repo, mock(ObligationChangeLog.class), CLOCK), null, new AiProperties(), null, null, null);
    }

    @Test
    void keepsOnlyWhatCitesRealParagraphs() throws Exception {
        Document d = loaded();
        ObligationRepository repo = mock(ObligationRepository.class);
        AiSimplifyService s = service(repo);
        AiResult r = new AiResult(
                AiResult.uncited("This direction sets how banks calculate capital for credit valuation adjustment risk.", " "),
                "",
                List.of(new AiResult.Duty("Calculate CVA capital using an approved approach", "Plain words.", List.of("3", "99"), "from April 1, 2027", "process", List.of("credit")),
                        new AiResult.Duty("Made-up duty", "No paragraph says this.", List.of("99"), "", "process", List.of()),
                        new AiResult.Duty("Keep records", "Plain.", List.of("Para 5."), "", "Urgent", List.of("cco"))),
                List.of(new AiResult.Consequence("Penalty under section 47A of the Banking Regulation Act.", List.of("Intro")),
                        new AiResult.Consequence("Invented penalty.", List.of())));

        assertEquals("Done", s.store(d, Simplifier.Answer.done(r, "claude-opus-5-5", 10, 5)));

        assertEquals("ai", d.summaryKind);
        assertEquals(1, d.summary.size(), "blank lines are dropped");
        assertNull(d.aiChanges);
        assertEquals(1, d.aiPenalties.size());
        assertEquals("Intro", d.aiPenalties.get(0).path("paras").get(0).asText());

        ArgumentCaptor<Obligation> saved = ArgumentCaptor.forClass(Obligation.class);
        verify(repo, times(2)).save(saved.capture());
        Obligation first = saved.getAllValues().get(0), second = saved.getAllValues().get(1);
        assertEquals("ai-md-13729-1", first.code);
        assertEquals("3", first.para, "a paragraph that doesn't exist is dropped from the citation");
        assertEquals("ai", first.source);
        assertEquals(DutyType.PROCESS, first.dutyType, "the AI's own sorting is kept when every value is known");
        assertEquals(List.of("credit"), first.functions);
        assertEquals(ClassifiedBy.AI, first.classifiedBy);
        assertEquals(List.of(), first.steps, "the due wording is no longer kept as a step");
        assertEquals(DueKind.ONGOING, first.dueKind, "a start date is not a deadline");
        assertEquals(java.time.LocalDate.of(2027, 4, 1), first.effectiveFrom);
        assertEquals("from April 1, 2027", first.dueText);
        String para3 = d.chapters.stream().flatMap(c -> c.paragraphs.stream()).filter(p -> p.no.equals("3")).findFirst().orElseThrow().body;
        assertEquals(para3.substring(first.quoteStart, first.quoteEnd), first.quote, "the quote is RBI's exact sentence, where it says");
        assertTrue(first.quote.length() < para3.strip().length() || para3.strip().equals(first.quote), "one sentence, not the whole paragraph");
        assertEquals("3", first.quotePara);
        assertEquals("Para 3", first.address);
        assertEquals(Obligation.ANCHOR_PARAGRAPH, first.quoteAnchor);
        assertEquals(com.eqomply.rbisimplify.obligation.QuoteSpan.sha(para3), first.quoteSourceSha);
        assertTrue(first.quoteVerified);
        assertEquals(Boolean.TRUE, first.checkSentenceFound);
        assertEquals("5", second.para);
        assertEquals(DutyType.RECORDS, second.dutyType, "an unknown duty type falls back to our keyword rules");
        assertEquals(List.of(), second.functions, "the rules' functions replace the AI's, not just its type");
        assertEquals(ClassifiedBy.RULES, second.classifiedBy);
        assertEquals(DueKind.UNDATED, second.dueKind);
    }

    /** A Direction that numbers its paragraphs again in each chapter. */
    private static Document repeating() {
        Document d = new Document();
        d.code = "md-rep";
        d.docType = "Master Direction";
        d.title = "Repeating numbers";
        d.issuedOn = LocalDate.of(2026, 11, 1);
        String[][] chapters = {{"Chapter I: Preliminary", "1", "These Directions shall come into force at once.", "2", "They apply to all NBFCs."},
                {"Chapter IV: Fair Practices", "2", "An NBFC shall give the borrower a loan application form in a language the borrower understands. "
                        + "The form shall list the documents to be submitted.", "3", "The NBFC shall acknowledge every application within 7 days."}};
        int ci = 0;
        for (String[] c : chapters) {
            com.eqomply.rbisimplify.document.Chapter ch = new com.eqomply.rbisimplify.document.Chapter();
            ch.document = d; ch.code = "c" + (++ci); ch.name = c[0]; ch.sortOrder = ci;
            for (int i = 1; i < c.length; i += 2) {
                com.eqomply.rbisimplify.document.Paragraph p = new com.eqomply.rbisimplify.document.Paragraph();
                p.chapter = ch; p.document = d; p.no = c[i]; p.body = c[i + 1]; p.sortOrder = i;
                ch.paragraphs.add(p);
            }
            d.chapters.add(ch);
        }
        return d;
    }

    @Test
    void aRepeatedNumberIsLabelledWithItsChapterAndABareCitationOfItIsDropped() {
        Document d = repeating();
        String prompt = AiSimplifyService.prompt(d);
        assertTrue(prompt.contains("[Para 1]"), "a number used once keeps its plain label");
        assertTrue(prompt.contains("[Para I/2]"));
        assertTrue(prompt.contains("[Para IV/2]"));
        assertTrue(AiSimplifyService.SYSTEM.contains("IV/2"), "the system prompt says to cite the labels exactly");

        ObligationRepository repo = mock(ObligationRepository.class);
        AiResult r = new AiResult(List.of(new AiResult.SummaryLine("NBFCs must give an application form.", List.of("IV/2"))), "",
                List.of(new AiResult.Duty("List the documents on the application form", "The form must list the documents.",
                                List.of("IV/2"), "", "process", List.of(), "The form shall list the documents to be submitted."),
                        new AiResult.Duty("Give a loan application form", "Plain.", List.of("2"), "", "process", List.of()),
                        new AiResult.Duty("Acknowledge applications within 7 days", "The NBFC must acknowledge each application within 7 days.",
                                List.of("Ch IV, 3"), "within 7 days", "process", List.of())),
                List.of());
        AiSimplifyService.StoreReport report = service(repo).storeWithReport(d, Simplifier.Answer.done(r, "m", 1, 1));
        assertEquals(3, report.dutiesReturned());
        assertEquals(2, report.dutiesKept());
        assertEquals(java.util.Map.of("cites a paragraph number used in more than one chapter", 1), report.dropped());
        assertEquals(List.of(List.of("IV/2")), d.summaryCitations);

        ArgumentCaptor<Obligation> saved = ArgumentCaptor.forClass(Obligation.class);
        verify(repo, times(2)).save(saved.capture());
        Obligation form = saved.getAllValues().get(0), ack = saved.getAllValues().get(1);
        assertEquals("IV/2", form.para);
        assertEquals("Ch IV, 2", form.address);
        assertEquals("The form shall list the documents to be submitted.", form.quote, "the AI's own quote, found word for word");
        assertEquals("IV/2", form.quotePara);
        assertTrue(form.quoteVerified);
        assertEquals("3", ack.para, "\"Ch IV, 3\" is paragraph 3, which is used once");
        assertEquals("The NBFC shall acknowledge every application within 7 days.", ack.quote);
        assertEquals(new com.eqomply.rbisimplify.obligation.DutyChecks(true, true, true, true, List.of()), ack.checks());
        assertTrue(ack.autoChecked());
    }

    @Test
    void aDutyNoLongerPlacedLosesTheOffsetsOfItsOlderQuote() {
        Document d = repeating();
        com.eqomply.rbisimplify.document.Paragraph summary = new com.eqomply.rbisimplify.document.Paragraph();
        summary.chapter = d.chapters.get(1); summary.document = d; summary.no = "5"; summary.sortOrder = 9;
        summary.body = "In short: acknowledge applications quickly.";
        d.chapters.get(1).paragraphs.add(summary);
        Obligation old = new Obligation();
        old.code = "ai-md-rep-1"; old.document = d; old.source = Obligation.SOURCE_AI; old.title = "Acknowledge applications";
        old.para = "5"; old.quote = "The NBFC shall acknowledge every application within 7 days.";
        old.quoteStart = 0; old.quoteEnd = old.quote.length(); old.quotePara = "3"; old.quoteAnchor = Obligation.ANCHOR_PARAGRAPH;
        old.quoteSourceSha = com.eqomply.rbisimplify.obligation.QuoteSpan.sha(old.quote); old.address = "Para 3"; old.citationAmbiguous = true;
        ObligationRepository repo = mock(ObligationRepository.class);
        when(repo.findByDocumentOrderBySortOrder(d)).thenReturn(new java.util.ArrayList<>(List.of(old)));

        AiResult r = new AiResult(List.of(), "", List.of(new AiResult.Duty("Acknowledge applications", "Plain.", List.of("5"), "", "process",
                List.of())), List.of());
        service(repo).storeWithReport(d, Simplifier.Answer.done(r, "m", 1, 1));

        assertEquals("In short: acknowledge applications quickly.", old.quote, "an editor's summary paragraph, never shown as RBI's words");
        assertNull(old.quoteAnchor, "the older reading's placing is gone");
        assertNull(old.quoteStart);
        assertNull(old.quoteSourceSha);
        assertFalse(old.citationAmbiguous);
        assertNull(old.address, "paragraph 5 isn't RBI's text, so it has no address of its own");
        assertFalse(old.autoChecked());
    }

    @Test
    void declinedAndFailedAnswersKeepTheExtract() throws Exception {
        Document d = loaded();
        AiSimplifyService s = service(mock(ObligationRepository.class));
        assertEquals("Declined", s.store(d, new Simplifier.Answer(null, "Declined", "claude-opus-5-5", 1, 0)));
        assertEquals("extract", d.summaryKind);
        assertEquals("Failed", s.store(d, new Simplifier.Answer(null, "Failed: timeout", "claude-opus-5-5", 0, 0)));
        assertEquals("timeout", d.aiError);
    }

    @Test
    void shortensALongModelNameToFitTheColumn() throws Exception {
        Document d = loaded();
        AiSimplifyService s = service(mock(ObligationRepository.class));
        s.store(d, new Simplifier.Answer(null, "Declined", "m".repeat(80), 1, 0));
        assertEquals(60, d.aiModel.length());
    }

    @Test
    @SuppressWarnings("unchecked")
    void aRunThatStoredAnswersRefreshesThePenalisedThemes() {
        var documents = mock(com.eqomply.rbisimplify.document.DocumentRepository.class);
        var simplifier = mock(Simplifier.class);
        var tx = mock(org.springframework.transaction.support.TransactionTemplate.class);
        var classification = mock(com.eqomply.rbisimplify.obligation.ClassificationBackfill.class);
        when(documents.findIdsToSimplify(any())).thenReturn(List.of(1L));
        when(tx.execute(any(org.springframework.transaction.support.TransactionCallback.class)))
                .thenReturn(new ChapterReading.Plan("the prompt", null, List.of()), new AiSimplifyService.StoreReport("Done", 0, 0, java.util.Map.of()));
        when(simplifier.simplify(anyString(), anyString())).thenReturn(new Simplifier.Answer(null, "Done", "m", 1, 1));
        var s = new AiSimplifyService(documents, null, simplifier, new AiProperties(), tx, null, classification);

        s.run(1);
        verify(classification).refreshPenalisedThemes();

        when(tx.execute(any(org.springframework.transaction.support.TransactionCallback.class)))
                .thenReturn(null, new AiSimplifyService.StoreReport("Skipped", 0, 0, java.util.Map.of()));
        s.run(1);
        verifyNoMoreInteractions(classification);
    }

    @Test
    void statusSaysWhichProviderAndWhyItIsOff() {
        var jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
        var off = new AiConfig.Off("gemini", "gemini-3.8-flash", "AI_PROVIDER is gemini, but GEMINI_API_KEY is empty.");
        var status = new AiSimplifyService(null, null, off, new AiProperties(), null, jdbc, null).status();
        assertEquals("gemini", status.get("provider"));
        assertEquals("gemini-3.8-flash", status.get("model"));
        assertEquals(false, status.get("keySet"));
        assertEquals("AI_PROVIDER is gemini, but GEMINI_API_KEY is empty.", status.get("problem"));
    }
}
