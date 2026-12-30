package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.ai.AiDutyPassService;
import com.eqomply.rbisimplify.ai.AiProperties;
import com.eqomply.rbisimplify.ai.AiSimplifyService;
import com.eqomply.rbisimplify.ai.Simplifier;
import com.eqomply.rbisimplify.jobs.JobResult.Outcome;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** How each service's result map turns into a run's outcome and one-line summary. */
class JobAdaptersTest {

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    @Test
    void feedsCountNewItemsAndFailOnlyWhenEveryFeedFailed() {
        Map<String, Object> mixed = map("RBI notifications", 3, "RBI press releases", "failed: HTTP 503");
        JobResult r = RssIngestJob.toResult(mixed);
        assertEquals(Outcome.SUCCEEDED, r.outcome());
        assertEquals("3 new items; 1 feed failed", r.summary());
        assertEquals(mixed, r.details());

        JobResult none = RssIngestJob.toResult(map("RBI notifications", 0, "RBI press releases", 1));
        assertEquals("1 new item", none.summary());

        JobResult failed = RssIngestJob.toResult(map("RBI notifications", "failed: HTTP 503"));
        assertEquals(Outcome.FAILED, failed.outcome());
        assertEquals("RBI notifications failed: HTTP 503", failed.error());
        assertEquals("No new items; 1 feed failed", failed.summary());
    }

    @Test
    void rbiImportSummarisesTextAndNotifications() {
        Map<String, Object> raw = map("text", map("asked", 40, "loaded", 12, "failed", 3),
                "notifications", map("tried", 41, "added", 2, "nextId", 12700));
        JobResult r = RbiImportJob.toResult(raw);
        assertEquals(Outcome.SUCCEEDED, r.outcome());
        assertEquals("Text read for 12 of 40 documents, 3 failed. 2 new notifications.", r.summary());

        JobResult quiet = RbiImportJob.toResult(map("text", map("asked", 0), "notifications", map("added", 0)));
        assertEquals("No documents were waiting for text. No new notifications.", quiet.summary());
    }

    @Test
    void rbiImportThatCouldNotReachRbiFails() {
        JobResult r = RbiImportJob.toResult(map("text", map("asked", 5, "loaded", 0, "failed", 5, "stopped", "RBI's site could not be reached 5 times in a row: timeout"),
                "notifications", map("added", 0)));
        assertEquals(Outcome.FAILED, r.outcome());
        assertEquals("RBI's site could not be reached 5 times in a row: timeout", r.error());
        assertNotNull(r.summary());
    }

    @Test
    void serviceSkipAndErrorKeysMapTheSameForEveryJob() {
        assertEquals(Outcome.SKIPPED, RbiImportJob.toResult(map("skipped", "a run is already going")).outcome());
        assertEquals(Outcome.SKIPPED, AiSimplifyJob.toResult(map("skipped", "a run is already going")).outcome());
        JobResult error = AiSimplifyJob.toResult(map("error", "database is down", "outcomes", Map.of()));
        assertEquals(Outcome.FAILED, error.outcome());
        assertEquals("database is down", error.error());
    }

    @Test
    void aiCountsOutcomesAndTokens() {
        Map<String, Integer> outcomes = new TreeMap<>(Map.of("Done", 3, "Failed", 1));
        JobResult r = AiSimplifyJob.toResult(map("outcomes", outcomes, "inputTokens", 123456L, "outputTokens", 7890L));
        assertEquals(Outcome.SUCCEEDED, r.outcome());
        assertEquals("3 done, 1 failed. 123,456 tokens in, 7,890 out.", r.summary());

        JobResult stopped = AiSimplifyJob.toResult(map("outcomes", Map.of("Failed", 5), "stoppedEarly", "5 documents failed in a row"));
        assertEquals(Outcome.FAILED, stopped.outcome());
        assertEquals("5 documents failed in a row", stopped.error());

        assertEquals("No documents were waiting. 0 tokens in, 0 out.", AiSimplifyJob.toResult(map("outcomes", Map.of())).summary());
    }

    @Test
    void aiCantRunWithoutAProviderAndSaysWhy() {
        Simplifier off = mock(Simplifier.class);
        when(off.available()).thenReturn(false);
        when(off.problem()).thenReturn("AI_PROVIDER is claude, but ANTHROPIC_API_KEY is empty.");
        AiSimplifyJob job = new AiSimplifyJob(mock(AiSimplifyService.class), off, new AiProperties());
        assertEquals(Optional.of("AI_PROVIDER is claude, but ANTHROPIC_API_KEY is empty."), job.unavailableReason());
        assertTrue(job.costsCredits());

        when(off.problem()).thenReturn(null);
        assertEquals(Optional.of("No API key is set."), job.unavailableReason());

        when(off.available()).thenReturn(true);
        assertEquals(Optional.empty(), job.unavailableReason());
    }

    @Test
    void dutyPassRunsOnlyByHandCostsCreditsAndNeedsAProvider() {
        Simplifier off = mock(Simplifier.class);
        AiProperties props = new AiProperties();
        AiDutyPassJob job = new AiDutyPassJob(mock(AiDutyPassService.class), off, props);
        assertEquals("ai-duty-pass", job.id());
        assertEquals("Fill in due dates and duty types with AI", job.name());
        assertFalse(job.scheduled());
        assertEquals("-", job.cron());
        assertTrue(job.costsCredits());
        assertTrue(job.description().contains("Up to 50 documents a run"), job.description());
        assertEquals(Optional.of("No API key is set."), job.unavailableReason());
        when(off.available()).thenReturn(true);
        assertEquals(Optional.empty(), job.unavailableReason());
    }

    @Test
    void reanchorRunsOnlyByHandFreeAndSaysWhereEachQuoteWent() {
        var service = mock(com.eqomply.rbisimplify.obligation.QuoteReanchor.class);
        ReanchorQuotesJob job = new ReanchorQuotesJob(service);
        assertEquals("re-anchor-quotes", job.id());
        assertFalse(job.scheduled());
        assertEquals("-", job.cron());
        assertFalse(job.costsCredits(), "no AI");
        assertEquals(Outcome.SKIPPED, job.run().outcome(), "a run already going");

        var report = new com.eqomply.rbisimplify.obligation.QuoteReanchor.Report(java.time.Instant.parse("2026-12-28T00:00:00Z"),
                22250, 12, 22230, 3, 2, 1, 2, 10, 0);
        when(service.run()).thenReturn(report);
        JobResult r = job.run();
        assertEquals(Outcome.SUCCEEDED, r.outcome());
        assertEquals("22,250 AI duties: 12 placed in RBI's text, 22,230 placed in their stored quote (RBI's text not stored), 3 already placed, "
                + "2 ambiguous, 1 not found in RBI's text, 2 with no quote. 10 duties pass every automatic check.", r.summary());
        assertEquals(22230, r.details().get("noSource"));
    }

    @Test
    void dutyPassSummarisesWhatItKeptAndWhatWaits() {
        JobResult r = AiDutyPassJob.toResult(map("documentsDone", 12, "documentsFailed", 0, "documentsLeft", 3, "waitingForText", 7, "dutiesDated", 30,
                "dutiesSorted", 41, "wordingsNotInText", 1, "inputTokens", 123456L, "outputTokens", 7890L));
        assertEquals(Outcome.SUCCEEDED, r.outcome());
        assertEquals("12 documents done: 30 duties dated, 41 sorted, 1 wording not found in the text. "
                + "3 documents left for the next run. 7 documents waiting for RBI's text. 123,456 tokens in, 7,890 out.", r.summary());

        JobResult quiet = AiDutyPassJob.toResult(map("documentsDone", 0, "waitingForText", 0));
        assertEquals("No documents done. 0 tokens in, 0 out.", quiet.summary());

        JobResult stopped = AiDutyPassJob.toResult(map("documentsDone", 1, "dutiesDated", 1, "documentsFailed", 5,
                "stoppedEarly", "5 documents failed in a row"));
        assertEquals(Outcome.FAILED, stopped.outcome());
        assertEquals("5 documents failed in a row", stopped.error());
        assertEquals("1 document done: 1 duty dated, 0 sorted, 0 wordings not found in the text. 5 failed. 0 tokens in, 0 out.",
                stopped.summary());
        assertEquals(Outcome.SKIPPED, AiDutyPassJob.toResult(map("skipped", "a run is already going")).outcome());
    }

    @Test
    void simplifyTakesShadowAndDocumentsAndNothingElse() {
        AiSimplifyService service = mock(AiSimplifyService.class);
        AiProperties props = new AiProperties();
        AiSimplifyJob job = new AiSimplifyJob(service, mock(Simplifier.class), props);
        assertEquals(Map.of("shadow", "true", "documents", "md-1,md-2"), job.checkOptions(Map.of("shadow", "TRUE", "documents", " md-1, md-2,md-1 ")));
        assertThrows(IllegalArgumentException.class, () -> job.checkOptions(Map.of("shadow", "yes")));
        assertThrows(IllegalArgumentException.class, () -> job.checkOptions(Map.of("documents", " , ")));
        assertThrows(IllegalArgumentException.class, () -> job.checkOptions(Map.of("limit", "5")));

        when(service.run(anyInt(), any())).thenReturn(map("outcomes", new TreeMap<>(Map.of("Done", 2)), "shadow", true, "inputTokens", 10L, "outputTokens", 2L));
        JobResult r = job.run(Map.of("shadow", "true", "documents", "md-1,md-2"));
        verify(service).run(2, new AiSimplifyService.RunOptions(true, java.util.List.of("md-1", "md-2")));
        assertEquals("Shadow run, nothing changed in the register: 2 done. 10 tokens in, 2 out.", r.summary());

        JobResult budget = AiSimplifyJob.toResult(map("outcomes", new TreeMap<>(Map.of("Done", 1)), "stoppedEarly", "monthly AI budget reached"));
        assertEquals(Outcome.FAILED, budget.outcome());
        assertEquals("monthly AI budget reached", budget.error());
    }

    @Test
    void aJobWithoutOptionsRefusesThem() {
        ScheduledJob plain = new ReanchorQuotesJob(mock(com.eqomply.rbisimplify.obligation.QuoteReanchor.class));
        assertEquals(Map.of(), plain.checkOptions(Map.of()));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> plain.checkOptions(Map.of("shadow", "true")));
        assertEquals("The job re-anchor-quotes takes no options, but was given shadow.", e.getMessage());
    }

    @Test
    void goldenScoreSummarisesTheOverallScores() {
        var scores = new com.eqomply.rbisimplify.golden.GoldenScorer.Scores(18.2, 90.0, 99.5, null, 83.1, 6.3);
        var result = new com.eqomply.rbisimplify.golden.GoldenScorer.Result(scores, null, scores, null, java.util.List.of(), java.util.List.of("md-9"),
                java.util.List.of("AI"), true, 13);
        JobResult r = GoldenScoreJob.toResult(new com.eqomply.rbisimplify.golden.GoldenScoreService.Run(4, java.time.Instant.parse("2026-12-28T00:00:00Z"), result));
        assertEquals(Outcome.SUCCEEDED, r.outcome());
        assertEquals("0 documents scored: recall 18.2%, precision 90%, citation accuracy 99.5%, clause accuracy not measured, exact sentence not measured, meaning kept 83.1%, "
                + "due agreement 6.3%. 1 hand-checked document isn't in the register.", r.summary());
        assertEquals(4L, r.details().get("goldenRunId"));
        assertFalse(new GoldenScoreJob(null).scheduled());
    }
}
