package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.ai.DutyPassRules.Candidate;
import com.eqomply.rbisimplify.ai.DutyPassRules.Header;
import com.eqomply.rbisimplify.ai.DutyPassRules.Verdict;
import com.eqomply.rbisimplify.obligation.*;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Which duties the AI due and duty type pass asks about, what it sends, and what it keeps of an answer. */
class DutyPassRulesTest {
    static final String PARA_41 = "Regulated Entities shall carry out periodic review of risk categorisation of accounts, "
            + "with such periodicity being at least once in every six months.";
    static final List<String> TEXT = List.of(PARA_41);

    static Candidate both() { return new Candidate(1, "ai-kyc-1", "Review risk categories of accounts", "Plain.", "41(1)", true, true); }

    static DutyPassResult.Item item(String wording, String type, List<String> functions) {
        return new DutyPassResult.Item("ai-kyc-1", wording, type, functions);
    }

    static Obligation aiRow() {
        Obligation o = new Obligation();
        o.id = 7L; o.code = "ai-kyc-7"; o.source = Obligation.SOURCE_AI; o.para = "41(1)"; o.title = "Review risk categories";
        o.dueKind = DueKind.UNDATED; o.dutyType = DutyType.PROCESS; o.classifiedBy = ClassifiedBy.RULES;
        return o;
    }

    @Test
    void aWordingFoundInTheCitedTextIsReadByTheDueRules() {
        Verdict v = DutyPassRules.judge(both(), item("At least once in every six months", "process", List.of()), TEXT);
        assertEquals(DueKind.RECURRING, v.due().kind());
        assertEquals(DueFrequency.HALF_YEARLY, v.due().frequency());
        assertEquals("At least once in every six months", v.due().text());
        assertEquals("41(1)", v.due().para());
        assertFalse(v.wordingNotInText());
    }

    @Test
    void aWordingNotInTheTextIsDroppedAndCounted() {
        Verdict v = DutyPassRules.judge(both(), item("every quarter", "process", List.of()), TEXT);
        assertNull(v.due());
        assertTrue(v.wordingNotInText());
        assertTrue(DutyPassRules.judge(both(), item("x".repeat(301), "", List.of()), List.of("x".repeat(400))).wordingNotInText(),
                "a whole paragraph is not a due wording");
    }

    @Test
    void aWordingTheRulesStillCannotDateChangesNothing() {
        Verdict v = DutyPassRules.judge(both(), item("periodic review", "process", List.of()), TEXT);
        assertNull(v.due());
        assertFalse(v.wordingNotInText(), "it is RBI's wording, just not a timing");
    }

    @Test
    void noWordingAndNoNeedLeaveTheDueAlone() {
        assertNull(DutyPassRules.judge(both(), item("", "process", List.of()), TEXT).due());
        Candidate datedAlready = new Candidate(1, "ai-kyc-1", "t", null, "41(1)", false, true);
        assertNull(DutyPassRules.judge(datedAlready, item("at least once in every six months", "records", List.of()), TEXT).due());
    }

    @Test
    void aSortingIsKeptOnlyWhenEveryValueIsKnown() {
        Verdict ok = DutyPassRules.judge(both(), item("", "records", List.of("ops", "cco", "ops")), TEXT);
        assertEquals(DutyType.RECORDS, ok.sort().type());
        assertEquals(List.of("cco", "ops"), ok.sort().functionValues());
        Verdict badType = DutyPassRules.judge(both(), item("", "urgent", List.of()), TEXT);
        assertNull(badType.sort());
        assertTrue(badType.sortRejected());
        assertTrue(DutyPassRules.judge(both(), item("", "records", List.of("cfo")), TEXT).sortRejected());
        Candidate sortedAlready = new Candidate(1, "ai-kyc-1", "t", null, "41(1)", true, false);
        assertNull(DutyPassRules.judge(sortedAlready, item("", "records", List.of()), TEXT).sort());
    }

    @Test
    void noAnswerForADutyKeepsEverything() {
        assertFalse(DutyPassRules.judge(both(), null, TEXT).changesAnything());
    }

    @Test
    void onlyUnsettledAiDutiesNoEditorTouchedAreCandidates() {
        Obligation o = aiRow();
        Candidate c = DutyPassRules.candidate(o).orElseThrow();
        assertTrue(c.needsDue() && c.needsSort());

        o.dueKind = DueKind.RECURRING;
        assertFalse(DutyPassRules.candidate(o).orElseThrow().needsDue());
        o.classifiedBy = ClassifiedBy.AI;
        assertTrue(DutyPassRules.candidate(o).isEmpty(), "dated and sorted: nothing to ask");

        Obligation reviewed = aiRow();
        reviewed.markReviewed(true, "editor1", Instant.EPOCH);
        assertTrue(DutyPassRules.candidate(reviewed).isEmpty());
        Obligation editorSorted = aiRow();
        editorSorted.classifiedBy = ClassifiedBy.EDITOR;
        assertTrue(DutyPassRules.candidate(editorSorted).isEmpty());
        Obligation editors = aiRow();
        editors.source = Obligation.SOURCE_EDITOR;
        assertTrue(DutyPassRules.candidate(editors).isEmpty());
        Obligation retired = aiRow();
        retired.retiredAt = Instant.EPOCH;
        assertTrue(DutyPassRules.candidate(retired).isEmpty());
        Obligation otherType = aiRow();
        otherType.dueKind = DueKind.EVENT; otherType.dutyType = DutyType.RETURN;
        assertTrue(DutyPassRules.candidate(otherType).isEmpty(), "the rules sorted it as a return");
    }

    @Test
    void theRequestHoldsEachCitedParagraphOnceAndEveryDuty() {
        ParagraphIndex index = new ParagraphIndex(List.of(
                new ParagraphIndex.Para("41(1)", "IV", "Chapter IV", PARA_41),
                new ParagraphIndex.Para("53", "IV", "Chapter IV", "In short: use software."),
                new ParagraphIndex.Para("54", "IV", "Chapter IV", "Verify the lists daily.")), null);
        CitedText text = new CitedText(List.of(index));
        List<Candidate> duties = List.of(both(),
                new Candidate(2, "ai-kyc-2", "Check lists", null, "41(1), 54", true, false),
                new Candidate(3, "ai-kyc-3", "Use alert software", null, "53", true, false));
        List<Candidate> asked = DutyPassRules.withText(duties, text);
        assertEquals(List.of("ai-kyc-1", "ai-kyc-2"), asked.stream().map(Candidate::code).toList(), "53 is an editor's summary, not RBI's text");

        String prompt = DutyPassRules.prompt(new Header("Master Direction", "KYC Directions", LocalDate.of(2025, 11, 28)), asked, text);
        assertEquals(1, prompt.split("\\[Para 41\\(1\\)]", -1).length - 1, prompt);
        assertTrue(prompt.contains("[Para 54]\nVerify the lists daily."), prompt);
        assertFalse(prompt.contains("In short"), prompt);
        assertTrue(prompt.contains("[Duty ai-kyc-2]\nTitle: Check lists\nCites: 41(1), 54"), prompt);
        assertTrue(prompt.contains("Plain: Plain."), prompt);
        assertTrue(prompt.startsWith("Type: Master Direction\nTitle: KYC Directions\nDated: 2025-11-28\n"), prompt);
    }

    @Test
    void answersAreFoundByCodeAndTheFirstOneCounts() {
        DutyPassResult r = new DutyPassResult(List.of(item("a", "process", List.of()),
                new DutyPassResult.Item(" ai-kyc-1 ", "b", "records", List.of()), new DutyPassResult.Item(null, "c", "x", null)));
        Map<String, DutyPassResult.Item> byCode = DutyPassRules.byCode(r);
        assertEquals(1, byCode.size());
        assertEquals("a", byCode.get("ai-kyc-1").dueWording());
        assertTrue(DutyPassRules.byCode(null).isEmpty());
        assertTrue(DutyPassRules.byCode(new DutyPassResult(null)).isEmpty());
    }

    @Test
    void applyingAVerdictListsWhatAReaderSeesChangeAndKeepsTheReview() {
        Obligation o = aiRow();
        Verdict v = DutyPassRules.judge(both(), item("at least once in every six months", "records", List.of("ops")), TEXT);
        var fields = AiDutyPassService.apply(o, v);
        assertEquals(List.of("due", "dutyType", "functions"), List.copyOf(fields.keySet()));
        assertEquals("at least once in every six months", fields.get("due").now());
        assertEquals("process", fields.get("dutyType").old());
        assertEquals(ClassifiedBy.AI, o.classifiedBy);
        assertEquals(DueKind.RECURRING, o.dueKind);
        assertEquals(ReviewState.UNCHECKED, o.reviewState);
    }
}
