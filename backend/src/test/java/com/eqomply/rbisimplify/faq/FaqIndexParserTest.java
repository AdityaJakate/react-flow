package com.eqomply.rbisimplify.faq;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FaqIndexParserTest {

    @Test
    void readsRbisFaqIndexUnderItsDepartments() {
        List<FaqIndexEntry> entries = FaqIndexParser.parse(FaqFixtures.index(), FaqFixtures.INDEX_URL);

        assertEquals(List.of("61", "68", "62", "92", "179", "126"), entries.stream().map(FaqIndexEntry::externalId).toList(),
                "the side menu's department links (dId=) are not FAQs");
        assertEquals(new FaqIndexEntry("92", "All you wanted to know about NBFCs", LocalDate.of(2026, 11, 11), "Non-banking"), entries.get(3));
        assertEquals(new FaqIndexEntry("62", "Senior Citizens Savings Scheme, 2004", LocalDate.of(2019, 12, 12), "Commercial Banking"), entries.get(2),
                "a row whose FAQ link carries only the date takes its title from the next link");
        assertEquals("Payment and Settlement System", entries.get(5).department());
    }

    @Test
    void anFaqListedTwiceIsKeptOnce() {
        String html = "<h2>Non-banking</h2><a href=\"FAQDisplay.aspx?Id=92\">Nov 11, 2026 NBFCs</a><a href=\"faqdisplay.aspx?id=92\">again</a>";
        assertEquals(1, FaqIndexParser.parse(html, FaqFixtures.INDEX_URL).size());
    }
}
