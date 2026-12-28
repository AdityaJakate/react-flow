package com.eqomply.rbisimplify.export;

import com.eqomply.rbisimplify.common.PublicLinks;
import com.eqomply.rbisimplify.document.Dtos.*;
import com.eqomply.rbisimplify.obligation.GateState;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Which lines leave the app: AI drafts never, high-risk lines only once an editor checked them. */
class ExportGateTest {
    static final LocalDate TODAY = RegisterFilesTest.TODAY;
    static final ZoneId IST = RegisterFilesTest.IST;

    static ObligationView duty(String code, String tag, String dutyType, boolean penalised) {
        return new ObligationView(code, "kyc", "KYC Directions", "12", "Duty " + code, "Plain.", null, List.of(), null, "ai", true,
                new SourceTagView(tag, null, null), null, RegisterFilesTest.fixed("2027-02-01"), null, dutyType, List.of(), "rules", penalised,
                "inherited");
    }

    @Test
    void theRules() {
        assertFalse(ExportGate.inRegisterFile("AI_UNCHECKED", false));
        assertTrue(ExportGate.inRegisterFile("AI_UNCHECKED", true), "the CSV includes AI drafts only when asked for by name");
        assertTrue(ExportGate.inRegisterFile("AUTO_CHECKED", false));
        assertFalse(ExportGate.inCalendar("AI_UNCHECKED", "process", false));
        assertTrue(ExportGate.inCalendar("AUTO_CHECKED", "process", false));
        assertFalse(ExportGate.inCalendar("AUTO_CHECKED", "return", false));
        assertFalse(ExportGate.inCalendar("AUTO_CHECKED", "prohibition", false));
        assertFalse(ExportGate.inCalendar("AUTO_CHECKED", "board_approval", false));
        assertFalse(ExportGate.inCalendar("AUTO_CHECKED", "policy", true), "a penalised theme is high risk");
        assertTrue(ExportGate.inCalendar("REVIEWED", "return", true), "an editor's check lets any line through");
        assertFalse(ExportGate.inDigest("AI_UNCHECKED"));
        assertTrue(ExportGate.inDigest("AUTO_CHECKED"));
        assertEquals("No lines left out.", ExportGate.leftOutLine(0, 0));
        assertEquals("1 line left out: AI drafts that no automatic check has passed. 1,200 lines left out: dated returns, prohibitions, "
                + "board approvals and penalised themes not yet checked by an editor.", ExportGate.leftOutLine(1, 1200));
    }

    @Test
    void theCsvAndCalendarSayWhatTheyLeftOut() {
        List<ObligationView> all = List.of(duty("a", "AI_UNCHECKED", "process", false), duty("b", "AUTO_CHECKED", "process", false),
                duty("c", "AUTO_CHECKED", "return", false), duty("d", "REVIEWED", "return", false), duty("e", "AUTO_CHECKED", "policy", true));
        List<ObligationView> csvRows = all.stream().filter(o -> ExportGate.inRegisterFile(o.sourceTag().kind(), false)).toList();
        RegisterSnapshot s = new RegisterSnapshot(csvRows, Map.of("kyc", RegisterFilesTest.doc("kyc", "KYC Directions", TODAY)), List.of(),
                Map.of(), null, false, TODAY, null, new GateState(true, List.of(), GateState.MET_LINE), all, 2, 1);

        List<List<String>> rows = RegisterCsv.rows(s, IST);
        assertEquals(List.of("1 line left out: AI drafts that no automatic check has passed."), rows.get(0));
        assertEquals(List.of("b", "c", "d", "e"), rows.subList(2, 6).stream().map(r -> r.get(0)).toList());
        assertEquals("Passed automatic checks · not read by a person", rows.get(2).get(13), "the Label column");
        assertEquals("Label", RegisterCsv.HEADER.get(13));

        RegisterCalendar.Built cal = RegisterCalendar.build(s, new PublicLinks("https://rbi.example.com"), IST);
        assertEquals(List.of("b-due-20270201@rbi-simplify", "d-due-20270201@rbi-simplify"), cal.events().stream().map(e -> e.uid()).toList(),
                "no AI draft, and no high-risk line an editor hasn't checked");
        assertEquals(3, cal.leftOutAiDrafts(), "a, and two 'takes effect' AI drafts");
        assertEquals(3, cal.leftOutHighRisk(), "c, e, and one 'takes effect' return");
        String ics = IcsWriter.write("RBI Simplify dates", cal.leftOutLine(), java.time.Instant.parse("2026-12-26T06:30:00Z"), cal.events());
        assertTrue(ics.contains("X-WR-CALDESC:3 lines left out: AI drafts"), ics);
    }
}
