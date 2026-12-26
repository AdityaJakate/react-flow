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
                List.of("This direction sets how banks calculate capital for credit valuation adjustment risk.", " "),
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
        assertEquals(d.chapters.stream().flatMap(c -> c.paragraphs.stream()).filter(p -> p.no.equals("3")).findFirst().orElseThrow().body.strip(),
                first.quote, "the quote is RBI's own wording");
        assertTrue(first.quoteVerified);
        assertEquals("5", second.para);
        assertEquals(DutyType.RECORDS, second.dutyType, "an unknown duty type falls back to our keyword rules");
        assertEquals(List.of(), second.functions, "the rules' functions replace the AI's, not just its type");
        assertEquals(ClassifiedBy.RULES, second.classifiedBy);
        assertEquals(DueKind.UNDATED, second.dueKind);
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
        when(tx.execute(any(org.springframework.transaction.support.TransactionCallback.class))).thenReturn("the prompt", "Done");
        when(simplifier.simplify(anyString(), anyString())).thenReturn(new Simplifier.Answer(null, "Done", "m", 1, 1));
        var s = new AiSimplifyService(documents, null, simplifier, new AiProperties(), tx, null, classification);

        s.run(1);
        verify(classification).refreshPenalisedThemes();

        when(tx.execute(any(org.springframework.transaction.support.TransactionCallback.class))).thenReturn(null, "Skipped");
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
