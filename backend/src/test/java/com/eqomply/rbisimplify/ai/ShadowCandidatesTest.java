package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.obligation.ClassifiedBy;
import com.eqomply.rbisimplify.obligation.DutyType;
import com.eqomply.rbisimplify.obligation.Obligation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** What a shadow run would change on a live duty, field by field. */
class ShadowCandidatesTest {
    static Obligation live() {
        Obligation o = new Obligation();
        o.code = "ai-md-1-1"; o.title = "Report frauds"; o.plain = "Report within 14 days."; o.quote = "Banks shall report frauds.";
        o.para = "8"; o.address = "Para 8"; o.dueText = "within 14 days"; o.dutyType = DutyType.RETURN; o.classifiedBy = ClassifiedBy.AI;
        return o;
    }

    static AiRunLog.Candidate candidate(String plain, String due, String type) {
        return new AiRunLog.Candidate(1, 1, 1, "Report frauds", plain, "8", "Banks shall report frauds.", due, type, List.of(), "Para 8",
                0, 26, "8", "sha", "paragraph");
    }

    @Test
    void listsOnlyFieldsThatDiffer() {
        assertEquals(Map.of(), ShadowCandidates.fields(live(), candidate("Report within 14 days. ", "within 14 days", "return")),
                "spacing alone is no change");
        var f = ShadowCandidates.fields(live(), candidate("Report every fraud within 14 days.", "", "process"));
        assertEquals(List.of("plain", "due", "dutyType"), List.copyOf(f.keySet()));
        assertEquals("within 14 days", f.get("due").old());
        assertNull(f.get("due").now(), "a blank due is no due");
        assertEquals("process", f.get("dutyType").now());
    }

    @Test
    void anEditorsDutyTypeIsNotCompared() {
        Obligation o = live();
        o.classifiedBy = ClassifiedBy.EDITOR;
        assertFalse(ShadowCandidates.fields(o, candidate(o.plain, o.dueText, "process")).containsKey("dutyType"));
    }
}
