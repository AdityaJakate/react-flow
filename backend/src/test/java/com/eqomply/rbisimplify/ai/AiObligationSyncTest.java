package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.ai.AiObligationSync.Duty;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.obligation.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Reading a document again keeps the codes of the duties it still finds. */
class AiObligationSyncTest {
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-26T06:00:00Z"), ZoneId.of("Asia/Kolkata"));
    static final ParagraphIndex TEXT = new ParagraphIndex(List.of(
            new ParagraphIndex.Para("6", "c1", null, "NBFCs shall report a change of address within one month."),
            new ParagraphIndex.Para("7", "c1", null, "NBFCs shall keep a register of complaints."),
            new ParagraphIndex.Para("8", "c1", null, "NBFCs shall review the policy every year.")), null);

    final List<Obligation> stored = new ArrayList<>();
    ObligationRepository repo;
    ObligationChangeLog log;
    AiObligationSync sync;
    Document d;

    @BeforeEach
    void setUp() {
        repo = mock(ObligationRepository.class);
        when(repo.findByDocumentOrderBySortOrder(any())).thenAnswer(i -> new ArrayList<>(stored));
        when(repo.save(any())).thenAnswer(i -> { stored.add(i.getArgument(0)); return i.getArgument(0); });
        log = mock(ObligationChangeLog.class);
        sync = new AiObligationSync(repo, log, CLOCK);
        d = new Document();
        d.code = "md-1";
    }

    static Duty duty(String title, String para, String quote, String due) {
        return new Duty(title, "Plain.", para, quote, due, "process", List.of());
    }

    Obligation byCode(String code) {
        return stored.stream().filter(o -> o.code.equals(code)).findFirst().orElseThrow();
    }

    @Test
    void aSecondReadingKeepsCodesRetiresDroppedDutiesAndNumbersNewOnesOnwards() {
        sync.sync(d, List.of(
                duty("Report a change of address within one month", "6", "NBFCs shall report a change of address within one month.", "Within one month"),
                duty("Keep a register of complaints", "7", "NBFCs shall keep a register of complaints.", null)), TEXT);
        assertEquals(List.of("ai-md-1-1", "ai-md-1-2"), stored.stream().map(o -> o.code).toList());
        verify(log, times(2)).added(any(), eq(d), eq("ai"));
        byCode("ai-md-1-1").markReviewed(true, "editor1", CLOCK.instant());

        AiObligationSync.Result second = sync.sync(d, List.of(
                duty("Report any change of address within one month", "6", "NBFCs shall report a change of address within one month.", "Within 30 days"),
                duty("Review the policy every year", "8", "NBFCs shall review the policy every year.", "Annually")), TEXT);

        assertEquals(new AiObligationSync.Result(1, 1, 0, 1), second);
        Obligation kept = byCode("ai-md-1-1");
        assertEquals("Report any change of address within one month", kept.title, "same paragraph and most words: the same duty");
        assertEquals(DueKind.EVENT, kept.dueKind);
        assertEquals(30, kept.dueWithinDays);
        assertEquals(ReviewState.UNCHECKED, kept.reviewState, "its words changed, so it needs checking again");
        assertNull(kept.reviewedBy);
        verify(log).changed(eq(kept), eq(d), eq("ai"), argThat((Map<String, ObligationText.FieldChange> m) ->
                m.keySet().equals(java.util.Set.of("title", "due"))));

        Obligation dropped = byCode("ai-md-1-2");
        assertNotNull(dropped.retiredAt);
        verify(log).retired(eq(dropped), eq(d), eq("ai"), any());

        Obligation added = byCode("ai-md-1-3");
        assertEquals(DueFrequency.ANNUAL, added.dueFrequency);
        assertTrue(added.quoteVerified);
    }

    @Test
    void anUnchangedReadingChangesNothing() {
        List<Duty> duties = List.of(duty("Keep a register of complaints", "7", "NBFCs shall keep a register of complaints.", null));
        sync.sync(d, duties, TEXT);
        AiObligationSync.Result again = sync.sync(d, duties, TEXT);
        assertEquals(new AiObligationSync.Result(0, 0, 1, 0), again);
        verify(log, never()).changed(any(), any(), any(), any());
    }

    @Test
    void aReadingThatSetsTheDueAfreshLetsTheAiDutyPassAskAgain() {
        List<Duty> duties = List.of(duty("Keep a register of complaints", "7", "NBFCs shall keep a register of complaints.", null));
        sync.sync(d, duties, TEXT);
        Obligation o = stored.get(0);
        o.dueAiCheckedAt = CLOCK.instant();
        sync.sync(d, duties, TEXT);
        assertEquals(CLOCK.instant(), o.dueAiCheckedAt, "nothing changed: not asked again");

        o.applyDueRule(DueRuleParser.parse("Annually", o.title, o.plain, o.para)); // what the pass kept
        sync.sync(d, duties, TEXT);
        assertEquals(DueKind.UNDATED, o.dueKind, "the new reading sets the due afresh");
        assertNull(o.dueAiCheckedAt, "so the pass asks about it again");
    }

    @Test
    void aRetiredNumberIsNeverUsedAgain() {
        sync.sync(d, List.of(duty("Keep a register of complaints", "7", null, null)), TEXT);
        sync.sync(d, List.of(), TEXT);
        sync.sync(d, List.of(duty("Something quite different to do", "8", null, null)), TEXT);
        assertEquals(List.of("ai-md-1-1", "ai-md-1-2"), stored.stream().map(o -> o.code).toList());
    }

    @Test
    void aQuoteNotInTheTextIsNotVerified() {
        sync.sync(d, List.of(duty("Keep a register of complaints", "7", "Words RBI never wrote.", null)), TEXT);
        assertFalse(stored.get(0).quoteVerified);
    }
}
