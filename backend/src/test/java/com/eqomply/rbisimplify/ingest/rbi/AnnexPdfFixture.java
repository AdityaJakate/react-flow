package com.eqomply.rbisimplify.ingest.rbi;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/** Builds small PDFs for tests with PDFBox itself: one line of text per entry, a new page for each list. TEST DATA. */
public final class AnnexPdfFixture {
    private AnnexPdfFixture() {}

    /** The annex every phase 3 test reads. Written for these tests in RBI's style; not an RBI annex. */
    public static final List<String> PAGE_ONE = List.of(
            "Annex I",
            "Format for reporting large exposures (TEST DATA)",
            "1. The NBFC shall report every large exposure in this format within",
            "15 days of the end of the quarter.",
            "2. The report shall be signed by the Chief Compliance Officer and shall show:",
            "(a) the name of the borrower;",
            "(b) the amount of the exposure.",
            "1");
    public static final List<String> PAGE_TWO = List.of(
            "2.1 Exposures below Rs. 5 crore need not be reported.",
            "3. The NBFC shall keep a copy of each report for eight years.",
            "2");

    public static byte[] pdf(List<List<String>> pages) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (List<String> lines : pages) {
                PDPage page = new PDPage();
                doc.addPage(page);
                try (PDPageContentStream s = new PDPageContentStream(doc, page)) {
                    s.beginText();
                    s.setFont(font, 11);
                    s.setLeading(16);
                    s.newLineAtOffset(60, 720);
                    for (String l : lines) { s.showText(l); s.newLine(); }
                    s.endText();
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    public static byte[] annex() throws IOException {
        return pdf(List.of(PAGE_ONE, PAGE_TWO));
    }

    /** A PDF with a page and no text, as a scanned annex reads. */
    public static byte[] blank() throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage());
            doc.save(out);
            return out.toByteArray();
        }
    }
}
