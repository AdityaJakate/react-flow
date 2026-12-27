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
}
