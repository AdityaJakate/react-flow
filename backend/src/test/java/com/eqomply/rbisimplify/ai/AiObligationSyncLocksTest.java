package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.ai.AiObligationSync.Duty;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.obligation.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** An editor's work survives a new AI reading: locked fields stay, edited duties aren't retired, rejected ones don't come back. */
class AiObligationSyncLocksTest {
    final List<Obligation> stored = new ArrayList<>();
    final List<RejectionMemory.Fingerprint> memory = new ArrayList<>();
    AiObligationSync sync;
    Document d;

    @BeforeEach
    void setUp() {
        ObligationRepository repo = mock(ObligationRepository.class);
        when(repo.findByDocumentOrderBySortOrder(any())).thenAnswer(i -> new ArrayList<>(stored));
        when(repo.save(any())).thenAnswer(i -> { stored.add(i.getArgument(0)); return i.getArgument(0); });
        ObligationRejections rejections = mock(ObligationRejections.class);
        when(rejections.forDocument(anyLong())).thenAnswer(i -> List.copyOf(memory));
        sync = new AiObligationSync(repo, mock(ObligationChangeLog.class), AiObligationSyncTest.CLOCK, rejections);
        d = new Document();
        d.id = 1L;
        d.code = "md-1";
    }

    static Duty duty(String title, String para, String quote, String due) {
        return new Duty(title, "Plain.", para, quote, due, "process", List.of());
    }

    @Test
    void lockedFieldsStayAndTheDutyIsStillMatchedByTheAisOwnTitle() {
        sync.sync(d, List.of(duty("Report a change of address within one month", "6",
                "NBFCs shall report a change of address within one month.", "Within one month")), AiObligationSyncTest.TEXT);
        Obligation o = stored.get(0);
        o.title = "Report a change of registered address to RBI within one month";
        o.dueText = "Within 30 days";
        o.lockedFields = new ArrayList<>(List.of(LockedFields.TITLE, LockedFields.DUE));

        AiObligationSync.Result r = sync.sync(d, List.of(duty("Report a change of address within one month", "6",
                "NBFCs shall report a change of address within one month.", "Within one month")), AiObligationSyncTest.TEXT);

        assertEquals(1, stored.size(), "matched by the AI's own title, not added again");
        assertEquals(0, r.added());
        assertEquals("Report a change of registered address to RBI within one month", o.title, "the editor's title stands");
        assertEquals("Within 30 days", o.dueText, "the editor's due wording stands");
        assertEquals("Report a change of address within one month", o.aiTitle);
    }

    @Test
    void anEditedDutyTheReadingDoesNotFindIsKeptNotRetired() {
        sync.sync(d, List.of(duty("Keep a register of complaints", "7", "NBFCs shall keep a register of complaints.", null)),
                AiObligationSyncTest.TEXT);
        Obligation o = stored.get(0);
        o.lockedFields = new ArrayList<>(List.of(LockedFields.PLAIN));

        AiObligationSync.Result r = sync.sync(d, List.of(), AiObligationSyncTest.TEXT);

        assertNull(o.retiredAt);
        assertEquals(1, r.keptEdited());
        assertEquals(0, r.retired());
    }

    @Test
    void aDutyAnEditorRejectedIsNotAddedBack() {
        memory.add(RejectionMemory.Fingerprint.of("7", "Keep a register of complaints"));
        AiObligationSync.Result r = sync.sync(d, List.of(
                duty("Keep a register of all complaints", "7", "NBFCs shall keep a register of complaints.", null),
                duty("Review the policy every year", "8", "NBFCs shall review the policy every year.", "Annually")), AiObligationSyncTest.TEXT);
        assertEquals(1, r.notAddedBack(), "same paragraph, most of the same words");
        assertEquals(1, r.added());
        assertEquals(List.of("Review the policy every year"), stored.stream().map(x -> x.title).toList());
    }

    @Test
    void aLockedCitationKeepsItsOwnQuoteAndAddress() {
        sync.sync(d, List.of(duty("Keep a register of complaints", "7", "NBFCs shall keep a register of complaints.", null)),
                AiObligationSyncTest.TEXT);
        Obligation o = stored.get(0);
        o.para = "6";
        o.address = "Para 6";
        o.quote = "NBFCs shall report a change of address within one month.";
        o.lockedFields = new ArrayList<>(List.of(LockedFields.PARA, LockedFields.ADDRESS));

        sync.sync(d, List.of(duty("Keep a register of complaints", "7", "NBFCs shall keep a register of complaints.", null)),
                AiObligationSyncTest.TEXT);
        assertEquals("6", o.para);
        assertEquals("Para 6", o.address);
        assertEquals("NBFCs shall report a change of address within one month.", o.quote);
        assertEquals("7", o.aiPara);
    }

    @Test
    void aReviewedDutyWhoseWordsChangeLosesItsWaitForASecondCheckToo() {
        sync.sync(d, List.of(duty("Keep a register of complaints", "7", "NBFCs shall keep a register of complaints.", null)),
                AiObligationSyncTest.TEXT);
        Obligation o = stored.get(0);
        o.markReviewed(true, "asha", AiObligationSyncTest.CLOCK.instant());
        o.awaitSecondCheck("high_risk_accept", "asha", AiObligationSyncTest.CLOCK.instant());
        sync.sync(d, List.of(duty("Keep a register of complaints", "7", "NBFCs shall keep a register of complaints.", "Every year")),
                AiObligationSyncTest.TEXT);
        assertEquals(ReviewState.UNCHECKED, o.reviewState);
        assertFalse(o.secondCheckPending());
    }
    @Test
    void aCheckedDutyTheReadingDoesNotFindIsKeptNotRetired() {
        sync.sync(d, List.of(duty("Keep a register of complaints", "7", "NBFCs shall keep a register of complaints.", null)),
                AiObligationSyncTest.TEXT);
        Obligation o = stored.get(0);
        o.markReviewed(true, "asha", AiObligationSyncTest.CLOCK.instant());

        AiObligationSync.Result r = sync.sync(d, List.of(), AiObligationSyncTest.TEXT);

        assertNull(o.retiredAt, "an editor checked it: only an editor takes it out");
        assertEquals(1, r.keptEdited());
        assertEquals(ReviewState.REVIEWED, o.reviewState);
    }

    @Test
    void aRejectWaitingForItsSecondCheckIsLeftAloneByANewReading() {
        sync.sync(d, List.of(duty("Keep a register of complaints", "7", "NBFCs shall keep a register of complaints.", null)),
                AiObligationSyncTest.TEXT);
        Obligation o = stored.get(0);
        o.awaitSecondCheck("reject", "asha", AiObligationSyncTest.CLOCK.instant());

        AiObligationSync.Result changed = sync.sync(d, List.of(duty("Keep a register of complaints", "7",
                "NBFCs shall keep a register of complaints.", "Every year")), AiObligationSyncTest.TEXT);
        assertTrue(o.secondCheckPending(), "the reject still waits for the second editor");
        assertEquals("reject", o.secondCheckReason);
        assertNull(o.dueText, "not changed by the reading");
        assertEquals(0, changed.changed());
        assertEquals(0, changed.added(), "the reading's duty is the rejected one, not a new one");

        AiObligationSync.Result missing = sync.sync(d, List.of(), AiObligationSyncTest.TEXT);
        assertNull(o.retiredAt, "retired only when the second check passes, with its memory");
        assertTrue(o.secondCheckPending());
        assertEquals(1, missing.keptEdited());
    }

    @Test
    void aCheckedDutyStaysTheEntitysWhenTheRulesReadAnotherBearer() {
        sync.sync(d, List.of(duty("Publish the list", "8", "The Reserve Bank shall publish the list.", null)), AiObligationSyncTest.TEXT);
        Obligation unchecked = stored.get(0);
        assertEquals("rbi", unchecked.bearer, "an unchecked AI duty follows the rules");

        unchecked.bearer = "entity";
        unchecked.bearerFrom = null;
        unchecked.markReviewed(true, "asha", AiObligationSyncTest.CLOCK.instant());
        sync.sync(d, List.of(duty("Publish the list", "8", "The Reserve Bank shall publish the list.", null)), AiObligationSyncTest.TEXT);
        assertEquals("entity", unchecked.bearer, "an editor checked it as the entity's: it stays in the register");
        assertEquals(ReviewState.REVIEWED, unchecked.reviewState);
    }
}
