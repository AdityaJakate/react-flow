package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.ai.DutyPassRules.Candidate;
import com.eqomply.rbisimplify.ai.DutyPassRules.Header;
import com.eqomply.rbisimplify.ai.Simplifier.Reply;
import com.eqomply.rbisimplify.obligation.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** The run loop of the pass, without a database: what is sent, what waits, and when a run stops. */
class AiDutyPassServiceTest {
    static final CitedText TEXT = new CitedText(List.of(new ParagraphIndex(
            List.of(new ParagraphIndex.Para("1", null, null, "Banks shall report it within 14 days.")), null)));

    Simplifier simplifier = mock(Simplifier.class);
    CitedTextReader reader = mock(CitedTextReader.class);
    CitedTextReader.Session session = mock(CitedTextReader.Session.class);
    ObligationRepository obligations = mock(ObligationRepository.class);
    TransactionTemplate tx = mock(TransactionTemplate.class);
    List<AiDutyPassService.DocumentDuties> docs = new ArrayList<>();
    AiDutyPassService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        when(reader.open()).thenReturn(session);
        doAnswer(i -> { ((Consumer<TransactionStatus>) i.getArgument(0)).accept(null); return null; }).when(tx).executeWithoutResult(any());
        when(obligations.findAllById(any())).thenReturn(List.of());
        service = new AiDutyPassService(null, tx, obligations, mock(ObligationChangeLog.class), reader, null, simplifier,
                new AiProperties(), Clock.fixed(Instant.parse("2026-12-26T06:30:00Z"), ZoneOffset.UTC)) {
            @Override List<DocumentDuties> candidates() { return docs; }
        };
    }

    void document(long id, CitedText text) {
        docs.add(new AiDutyPassService.DocumentDuties(id, new Header("Circular", "Doc " + id, null),
                List.of(new Candidate(id * 10, "ai-" + id + "-1", "Report it", null, "1", true, false))));
        when(session.of(id)).thenReturn(text);
    }

    @Test
    void sendsUpToTheLimitAndCountsDocumentsWaitingForText() {
        document(1, TEXT); document(2, CitedText.NONE); document(3, TEXT); document(4, CitedText.NONE);
        when(simplifier.fillDuties(anyString(), anyString())).thenReturn(Reply.done(new DutyPassResult(List.of()), "m", 100, 20));
        Map<String, Object> r = service.run(1);
        verify(simplifier, times(1)).fillDuties(anyString(), anyString());
        assertEquals(1, r.get("documentsDone"));
        assertEquals(2, r.get("waitingForText"), "every waiting document is counted, past the limit too");
        assertEquals(1, r.get("documentsLeft"));
        assertEquals(100L, r.get("inputTokens"));
        assertEquals(20L, r.get("outputTokens"));
        assertNull(r.get("stoppedEarly"));
    }

    @Test
    void stopsAfterFiveFailuresInARow() {
        for (long id = 1; id <= 7; id++) document(id, TEXT);
        when(simplifier.fillDuties(anyString(), anyString())).thenReturn(Reply.failed("timeout", "m", 0, 0));
        Map<String, Object> r = service.run(50);
        verify(simplifier, times(5)).fillDuties(anyString(), anyString());
        assertEquals("5 documents failed in a row", r.get("stoppedEarly"));
        assertEquals(5, r.get("documentsFailed"));
        verify(tx, never()).executeWithoutResult(any());
    }

    @Test
    void aThrowingProviderCountsAsAFailureAndADeclineIsStoredAsAsked() {
        document(1, TEXT); document(2, TEXT);
        when(simplifier.fillDuties(anyString(), anyString()))
                .thenThrow(new IllegalStateException("down"))
                .thenReturn(Reply.declined("m", 5, 0));
        Map<String, Object> r = service.run(50);
        assertEquals(1, r.get("documentsFailed"));
        assertEquals(1, r.get("documentsDeclined"));
        verify(tx, times(1)).executeWithoutResult(any());
    }

    @Test
    void aRunGoingNowIsNotStartedTwice() {
        document(1, TEXT);
        when(simplifier.fillDuties(anyString(), anyString())).thenAnswer(i -> {
            assertEquals("a run is already going", service.run(50).get("skipped"));
            return Reply.done(new DutyPassResult(List.of()), "m", 1, 1);
        });
        assertEquals(1, service.run(50).get("documentsDone"));
    }
}
