package com.eqomply.rbisimplify.export;

import com.eqomply.rbisimplify.export.IcsWriter.CalendarEvent;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WritersTest {

    @Test
    void csvHasABomCrlfAndRfc4180Quoting() {
        String csv = CsvWriter.write(List.of(List.of("a", "b,c", "say \"hi\""), Arrays.asList("line\nbreak", null, "")));
        assertTrue(csv.startsWith("\uFEFF"));
        assertEquals("\uFEFFa,\"b,c\",\"say \"\"hi\"\"\"\r\n\"line\nbreak\",,\r\n", csv);
    }

    @Test
    void csvNeverStartsACellWithAFormula() {
        assertEquals("\"'=HYPERLINK(\"\"x\"\")\"", CsvWriter.cell("=HYPERLINK(\"x\")"));
        assertEquals("'+91 98", CsvWriter.cell("+91 98"));
        assertEquals("'-1", CsvWriter.cell("-1"));
        assertEquals("'@SUM(A1)", CsvWriter.cell("@SUM(A1)"));
        assertEquals("'\tx", CsvWriter.cell("\tx"));
        assertEquals("a=b", CsvWriter.cell("a=b"));
        assertEquals("", CsvWriter.cell(null));
    }

    @Test
    void icsEscapesFoldsAndReadsBack() {
        String longText = "Report to RBI; within 30 days, by e-mail \\ portal. " + "Très long — ".repeat(12);
        String ics = IcsWriter.write("RBI Simplify dates", Instant.parse("2026-12-26T06:30:00Z"), List.of(
                new CalendarEvent("o1-due-20270331@rbi-simplify", LocalDate.of(2027, 3, 31), "Due: File; the, return",
                        longText + "\nPara 12.", "https://example.com/documents/kyc")));
        for (String line : ics.split("\r\n")) assertTrue(line.getBytes(StandardCharsets.UTF_8).length <= 75, line);
        assertTrue(ics.contains("SUMMARY:Due: File\\; the\\, return\r\n"));
        IcsReader.Calendar cal = IcsReader.read(ics);
        assertEquals("2.0", cal.properties().get("VERSION"));
        assertEquals(IcsWriter.PRODID, cal.properties().get("PRODID"));
        assertEquals(1, cal.events().size());
        Map<String, String> e = cal.events().get(0);
        assertEquals("o1-due-20270331@rbi-simplify", e.get("UID"));
        assertEquals("20270331", e.get("DTSTART;VALUE=DATE"));
        assertEquals("20270401", e.get("DTEND;VALUE=DATE"));
        assertEquals("20261226T063000Z", e.get("DTSTAMP"));
        assertEquals("Due: File; the, return", e.get("SUMMARY"));
        assertEquals(longText + "\nPara 12.", e.get("DESCRIPTION"));
        assertEquals("https://example.com/documents/kyc", e.get("URL"));
    }

    @Test
    void icsDropsControlCharactersATextValueMayNotHold() {
        assertEquals("Due\\, soon\\nnow\ttab", IcsWriter.escape("Due,\u0000 soon\u0007\nnow\ttab\u001B"));
        String ics = IcsWriter.write("x", Instant.parse("2026-12-26T06:30:00Z"),
                List.of(new CalendarEvent("o1-due-20270101@rbi-simplify", java.time.LocalDate.of(2027, 1, 1), "A\u000Bb", "c\u007Fd", null)));
        assertTrue(ics.contains("SUMMARY:Ab\r\n"));
        assertTrue(ics.contains("DESCRIPTION:cd\r\n"));
    }

    @Test
    void foldingNeverSplitsACharacter() {
        StringBuilder out = new StringBuilder();
        IcsWriter.line(out, "DESCRIPTION:" + "₹".repeat(60));
        for (String line : out.toString().split("\r\n")) {
            byte[] b = line.getBytes(StandardCharsets.UTF_8);
            assertTrue(b.length <= 75);
            assertEquals(line, new String(b, StandardCharsets.UTF_8));
        }
        assertEquals("DESCRIPTION:" + "₹".repeat(60), out.toString().replace("\r\n ", "").replace("\r\n", ""));
    }

    @Test
    void scopeIsMineOnlyWithAnEntityType() {
        assertEquals(ExportScope.MINE, ExportScope.resolve(null, Map.of("entityType", "NBFC")));
        assertEquals(ExportScope.ALL, ExportScope.resolve(null, Map.of()));
        assertEquals(ExportScope.ALL, ExportScope.resolve("all", Map.of("entityType", "NBFC")));
        assertThrows(IllegalArgumentException.class, () -> ExportScope.resolve("mine", Map.of()));
        assertThrows(IllegalArgumentException.class, () -> ExportScope.resolve("everyone", Map.of()));
    }
}
