package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.obligation.*;
import com.eqomply.rbisimplify.obligation.ObligationText.FieldChange;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The pure rules of review: edits and their meaning, second checks, audit sampling, batch accept, risk and contacts. */
class ReviewRulesTest {
    static Obligation duty() {
        Obligation o = new Obligation();
        o.code = "ai-md-1-1";
        o.source = Obligation.SOURCE_AI;
        o.title = "Report frauds to RBI within 14 days";
        o.plain = "Banks must report each fraud to RBI within 14 days of finding it.";
        o.para = "8";
        o.dueText = "within 14 days";
        o.dueKind = DueKind.EVENT;
        o.dutyType = DutyType.PROCESS;
        return o;
    }

    // ---------- DutyEdit ----------

    @Test
    void anEditListsOnlyTheFieldsThatDiffer() {
        Obligation o = duty();
        Map<String, FieldChange> diff = DutyEdit.diff(o, new DutyEdit.Changes("Report frauds to RBI within 14 days", "New plain.",
                null, null, null, null, null));
        assertEquals(List.of("plain"), List.copyOf(diff.keySet()));
        assertEquals("New plain.", diff.get("plain").now());
        assertThrows(IllegalArgumentException.class, () -> DutyEdit.diff(o, new DutyEdit.Changes(" ", null, null, null, null, null, null)));
        assertThrows(IllegalArgumentException.class, () -> DutyEdit.diff(o, new DutyEdit.Changes(null, null, null, null, null, "nope", null)));
        Map<String, FieldChange> sorted = DutyEdit.diff(o, new DutyEdit.Changes(null, null, null, null, null, "return", List.of("cco")));
        assertEquals("return", sorted.get("dutyType").now());
        assertEquals("cco", sorted.get("functions").now());
    }

    @Test
    void aChangedNumberMeaningWordOrCitationChangesTheMeaningButRewordingDoesNot() {
        Obligation o = duty();
        assertEquals(List.of(), DutyEdit.meaningChanges(DutyEdit.diff(o, new DutyEdit.Changes(
                "Report frauds to RBI within fourteen days", null, null, null, null, null, null))), "fourteen is 14");
        assertEquals(List.of(DutyEdit.MeaningChange.NUMBER_OR_DATE), DutyEdit.meaningChanges(DutyEdit.diff(o, new DutyEdit.Changes(
                "Report frauds to RBI within 21 days", null, null, null, null, null, null))));
        assertEquals(List.of(DutyEdit.MeaningChange.MEANING_WORD), DutyEdit.meaningChanges(DutyEdit.diff(o, new DutyEdit.Changes(
                null, "Banks may report each fraud to RBI within 14 days of finding it.", null, null, null, null, null))));
        assertEquals(List.of(DutyEdit.MeaningChange.CITATION), DutyEdit.meaningChanges(DutyEdit.diff(o, new DutyEdit.Changes(
                null, null, null, "9", null, null, null))));
        assertEquals(List.of(), DutyEdit.meaningChanges(DutyEdit.diff(o, new DutyEdit.Changes(
                null, "Banks must tell RBI about each fraud within 14 days of finding it.", null, null, null, null, null))));
    }

    @Test
    void lockedFieldsAreKeptInOneOrder() {
        assertEquals(List.of("title", "due", "dutyType"), LockedFields.with(List.of("dutyType"), List.of("due", "title", "due")));
    }

    // ---------- SecondCheckPolicy ----------

    @Test
    void aTypeIsInFullSecondChecksUntilAHundredLinesAreAuditedWithFewErrors() {
        assertEquals(SecondCheckPolicy.Mode.FULL, SecondCheckPolicy.mode(new SecondCheckPolicy.Audits(99, 0, 10, 0)).mode());
        assertEquals(SecondCheckPolicy.Mode.SAMPLE, SecondCheckPolicy.mode(new SecondCheckPolicy.Audits(100, 2, 10, 0)).mode());
        assertEquals(SecondCheckPolicy.Mode.FULL, SecondCheckPolicy.mode(new SecondCheckPolicy.Audits(100, 3, 10, 0)).mode(), "3% errors");
        SecondCheckPolicy.Decision back = SecondCheckPolicy.mode(new SecondCheckPolicy.Audits(200, 2, 20, 1));
        assertEquals(SecondCheckPolicy.Mode.FULL, back.mode(), "5% in the last 30 days puts it back");
        assertTrue(back.why().contains("last 30 days"), back.why());
        assertNull(SecondCheckPolicy.Audits.NONE.errorRate());
    }

    @Test
    void whichVerdictsWaitForASecondEditor() {
        var full = SecondCheckPolicy.Mode.FULL;
        var sample = SecondCheckPolicy.Mode.SAMPLE;
        assertEquals("edit", SecondCheckPolicy.waitFor(Verdict.EDIT, false, sample, true), "a meaning change always waits");
        assertNull(SecondCheckPolicy.waitFor(Verdict.EDIT, false, full, false));
        assertEquals("high_risk_edit", SecondCheckPolicy.waitFor(Verdict.EDIT, true, full, false));
        assertNull(SecondCheckPolicy.waitFor(Verdict.EDIT, true, sample, false));
        assertEquals("reject", SecondCheckPolicy.waitFor(Verdict.REJECT, true, sample, false), "rejecting a high-risk duty always waits");
        assertNull(SecondCheckPolicy.waitFor(Verdict.REJECT, false, full, false));
        assertEquals("high_risk_accept", SecondCheckPolicy.waitFor(Verdict.ACCEPT, true, full, false));
        assertNull(SecondCheckPolicy.waitFor(Verdict.ACCEPT, true, sample, false));
        assertNull(SecondCheckPolicy.waitFor(Verdict.ACCEPT, false, full, false));
        assertEquals("high_risk_add", SecondCheckPolicy.waitFor(Verdict.ADD, true, full, false));
    }

    // ---------- AuditSampler ----------

    @Test
    void samplingIsTheSameEveryTimeAndNearTheRate() {
        int sampled = 0;
        for (int i = 0; i < 2000; i++) {
            boolean a = AuditSampler.sampled("ai-x-" + i + "|" + i, 10);
            assertEquals(a, AuditSampler.sampled("ai-x-" + i + "|" + i, 10));
            if (a) sampled++;
        }
        assertTrue(sampled > 140 && sampled < 260, "about 10%: " + sampled);
        assertTrue(AuditSampler.sampled("anything", 100));
        assertFalse(AuditSampler.sampled("anything", 0));
    }

    @Test
    void aBatchSendsOneInFiveAtLeastOne() {
        assertEquals(1, AuditSampler.batchPicks(List.of("a"), "b-1").size());
        assertEquals(1, AuditSampler.batchPicks(List.of("a", "b", "c", "d", "e"), "b-1").size());
        assertEquals(2, AuditSampler.batchPicks(List.of("a", "b", "c", "d", "e", "f"), "b-1").size());
        assertEquals(AuditSampler.batchPicks(List.of("a", "b", "c", "d", "e", "f", "g"), "b-9"),
                AuditSampler.batchPicks(List.of("g", "f", "e", "d", "c", "b", "a"), "b-9"), "the order given doesn't matter");
    }

    // ---------- BatchRules ----------

    static Obligation clean() {
        Obligation o = duty();
        o.dueKind = DueKind.ONGOING;
        o.checkSentenceFound = true; o.checkFactsMatch = true; o.checkMeaningKept = true; o.checkDueRead = true;
        return o;
    }

    @Test
    void onlyCleanLowRiskLinesToCheckCanBeBatchAccepted() {
        assertNull(BatchRules.refusal(clean()));
        Obligation risky = clean(); risky.dutyType = DutyType.RETURN;
        assertEquals("high risk", BatchRules.refusal(risky));
        Obligation dated = clean(); dated.dueKind = DueKind.FIXED;
        assertEquals("high risk", BatchRules.refusal(dated));
        Obligation draft = clean(); draft.checkFactsMatch = false;
        assertEquals("not passed every automatic check", BatchRules.refusal(draft));
        Obligation doubted = clean(); doubted.aiCheck = Obligation.AI_CHECK_PARTLY;
        assertEquals("not passed every automatic check", BatchRules.refusal(doubted), "the AI checker lowers the label");
        Obligation done = clean(); done.markReviewed(true, "asha", Instant.EPOCH);
        assertEquals("already checked", BatchRules.refusal(done));
        Obligation waiting = clean(); waiting.awaitSecondCheck("edit", "asha", Instant.EPOCH);
        assertEquals("waits for a second check", BatchRules.refusal(waiting));
    }

    @Test
    void batchAcceptTurnsOffAboveThreePercentErrors() {
        assertNull(BatchRules.offBecause(0, 0));
        assertNull(BatchRules.offBecause(100, 3));
        String off = BatchRules.offBecause(40, 2);
        assertEquals("Batch accept is off: 2 of 40 batch lines audited in the last 30 days had errors (5%, over 3%).", off);
    }

    // ---------- DutyRisk ----------

    @Test
    void theQueueGroupsReportsThenHighRiskThenFailedChecks() {
        Obligation o = clean();
        assertEquals(DutyRisk.Group.REST, DutyRisk.group(o, false));
        assertEquals(DutyRisk.Group.REPORTS, DutyRisk.group(o, true));
        o.aiCheck = Obligation.AI_CHECK_DOES_NOT_SUPPORT;
        assertEquals(DutyRisk.Group.FAILED_CHECKS, DutyRisk.group(o, false));
        assertEquals(List.of("open_report", "ai_checker_does_not_support"), DutyRisk.reasons(o, true).stream().map(DutyRisk.Reason::code).toList());
        o.penalisedTheme = true;
        assertEquals(DutyRisk.Group.HIGH_RISK, DutyRisk.group(o, false));
        Obligation dated = clean(); dated.dueKind = DueKind.RECURRING; dated.dutyType = DutyType.RETURN;
        assertEquals(List.of("dated_due", "return"), DutyRisk.reasons(dated, false).stream().map(DutyRisk.Reason::code).toList());
    }

    // ---------- Reasons and verdicts ----------

    @Test
    void reasonsAreCheckedAndOtherNeedsANote() {
        assertNull(ReviewVerdicts.reason(null, null, false));
        assertThrows(IllegalArgumentException.class, () -> ReviewVerdicts.reason(null, null, true));
        assertThrows(IllegalArgumentException.class, () -> ReviewVerdicts.reason("nope", null, true));
        assertThrows(IllegalArgumentException.class, () -> ReviewVerdicts.reason("other", " ", true));
        assertEquals("other", ReviewVerdicts.reason("other", "RBI withdrew it in 2025.", true));
        assertEquals("wrong_paragraph", ReviewVerdicts.reason("wrong_paragraph", null, true));
        assertEquals(8, ReasonCode.views().size());
        assertThrows(IllegalArgumentException.class, () -> Verdict.of("approve"));
        assertTrue(Verdict.of("split").needsReason);
    }

    // ---------- Contacts and report kinds ----------

    @Test
    void contactsAreMasked() {
        assertEquals("a***@gmail.com", ContactMask.mask("asha@gmail.com"));
        assertEquals("******3210", ContactMask.mask("98765 43210"));
        assertEquals("********3210", ContactMask.mask("+91 98765 43210"), "every digit but the last four");
        assertEquals("@***", ContactMask.mask("@asha_handle"));
        assertEquals("t***", ContactMask.mask("telegram asha"));
        assertNull(ContactMask.mask(" "));
    }

    @Test
    void reportStatusesAcceptTheOlderNewAndDone() {
        assertEquals("received", ReportKinds.status("new"));
        assertEquals("no_change", ReportKinds.status("done"));
        assertEquals("being_checked", ReportKinds.status("being_checked"));
        assertThrows(IllegalArgumentException.class, () -> ReportKinds.status("all"));
        assertEquals(List.of("received", "being_checked"), ReportKinds.filter("new"));
        assertEquals(List.of("fixed", "no_change"), ReportKinds.filter("done"));
        assertEquals(4, ReportKinds.filter("all").size());
        assertEquals("other", ReportKinds.type(null));
        assertThrows(IllegalArgumentException.class, () -> ReportKinds.type("rude"));
    }

    // ---------- Labels ----------

    @Test
    void aVerdictWaitingForASecondCheckHasItsOwnLabel() {
        Obligation o = clean();
        o.markReviewed(true, "asha", Instant.EPOCH);
        o.awaitSecondCheck("edit", "asha", Instant.EPOCH);
        SourceTag tag = SourceTag.of(o);
        assertEquals(SourceTag.Kind.SECOND_CHECK_PENDING, tag.kind());
        assertEquals("Edited, second check pending", SourceTagText.of(tag, java.time.ZoneOffset.UTC));
        o.awaitSecondCheck("high_risk_accept", "asha", Instant.EPOCH);
        assertEquals("Checked once, second check pending", SourceTagText.of(SourceTag.of(o), java.time.ZoneOffset.UTC));
        assertFalse(com.eqomply.rbisimplify.export.ExportGate.inCalendar(tag.kind().name(), "process", false));
        assertTrue(com.eqomply.rbisimplify.export.ExportGate.inRegisterFile(tag.kind().name()));
        o.markReviewed(false, null, null);
        assertFalse(o.secondCheckPending(), "going back to the queue ends the wait");
    }

    @Test
    void theAiCheckerOnlyLowersTheLabel() {
        Obligation o = clean();
        assertEquals(SourceTag.Kind.AUTO_CHECKED, SourceTag.of(o).kind());
        o.aiCheck = Obligation.AI_CHECK_SUPPORTS;
        assertEquals(SourceTag.Kind.AUTO_CHECKED, SourceTag.of(o).kind());
        o.aiCheck = Obligation.AI_CHECK_PARTLY;
        assertEquals(SourceTag.Kind.AI_UNCHECKED, SourceTag.of(o).kind());
        Obligation draft = duty();
        draft.aiCheck = Obligation.AI_CHECK_SUPPORTS;
        assertEquals(SourceTag.Kind.AI_UNCHECKED, SourceTag.of(draft).kind(), "never raises");
    }

    @Test
    void rejectionFingerprintsMatchTheSameDutyReworded() {
        var f = RejectionMemory.Fingerprint.of("6, 7", "Keep a register of complaints");
        assertTrue(RejectionMemory.remembered(RejectionMemory.Fingerprint.of("7,6", "keep a REGISTER of complaints!"), List.of(f)));
        assertTrue(RejectionMemory.remembered(RejectionMemory.Fingerprint.of("6, 7", "Keep a register of all complaints"), List.of(f)));
        assertFalse(RejectionMemory.remembered(RejectionMemory.Fingerprint.of("8", "Keep a register of complaints"), List.of(f)), "other paragraph");
        assertFalse(RejectionMemory.remembered(RejectionMemory.Fingerprint.of("6, 7", "Review the complaints policy yearly"), new ArrayList<>(List.of(f))));
    }
}
