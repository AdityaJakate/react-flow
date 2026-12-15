package com.eqomply.rbisimplify.ingest.rbi;

import com.eqomply.rbisimplify.document.Document;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class RbiImportStoreTest {

    private final RbiImportService service = new RbiImportService(null, null, null, new RbiImportProperties(), null, null);

    private static RbiPageParser.Page page(String name) throws Exception {
        try (InputStream in = RbiImportStoreTest.class.getResourceAsStream("/rbi/" + name)) {
            return RbiPageParser.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8), "https://www.rbi.org.in/Scripts/");
        }
    }

    @Test
    void storesChaptersSummaryAndCoverForAPendingDocument() throws Exception {
        Document d = new Document();
        d.docType = "Master Circular";
        d.applicabilityFrom = "pending";
        assertEquals("Loaded", service.store(d, page("md-13729-part.html")));
        assertEquals(3, d.chapters.size());
        assertEquals("1", d.chapters.get(0).paragraphs.get(0).no);
        assertNotNull(d.chapters.get(0).paragraphs.get(0).history, "history must not be null for the database");
        assertEquals("extract", d.summaryKind);
        assertTrue(d.summary.get(0).startsWith("Who it covers: These Directions shall be applicable to Commercial Banks"));
        assertEquals("These Directions shall come into effect from April 1, 2027.", d.effectiveText);
        assertEquals("text", d.applicabilityFrom);
        assertEquals("{\"attr\":\"entityType\",\"in\":[\"SCB\"]}", new ObjectMapper().writeValueAsString(d.applicability));
        assertTrue(d.reason.startsWith("Read from RBI's text: \"These Directions shall be applicable"));
    }

    @Test
    void keepsEditorTextAndListingRules() throws Exception {
        Document d = new Document();
        d.summary.add("Written by an editor");
        d.chapters.add(new com.eqomply.rbisimplify.document.Chapter());
        assertEquals("Kept editor text", service.store(d, page("md-13729-part.html")));
        assertEquals(1, d.chapters.size());
        assertNull(d.applicability, "a rule from RBI's listing is not replaced");
        assertEquals("RBI/DOR/2026-27/474 DOR.MRG.REC.No.246/00-00-001/2026-27", d.refNo);
    }

    @Test
    void pageUrlUsesTheConfiguredBase() {
        RbiImportProperties p = new RbiImportProperties();
        p.setBaseUrl("http://mirror.test/Scripts");
        RbiImportService s = new RbiImportService(null, null, null, p, null, null);
        Document d = new Document();
        d.sourceUrl = "https://www.rbi.org.in/Scripts/BS_ViewMasDirections.aspx?id=13729";
        assertEquals("http://mirror.test/Scripts/BS_ViewMasDirections.aspx?id=13729", s.pageUrl(d));
    }
}
