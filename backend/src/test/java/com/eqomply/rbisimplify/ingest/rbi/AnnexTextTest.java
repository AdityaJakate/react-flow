package com.eqomply.rbisimplify.ingest.rbi;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** TEST DATA: the annex texts and page links were written for these tests in RBI's style. */
class AnnexTextTest {

    @Test
    void aGeneratedPdfIsReadAndSplitAtItsNumberedLines() throws Exception {
        byte[] pdf = AnnexPdfFixture.annex();
        assertTrue(AnnexText.isPdf(pdf));
        AnnexText.Read read = AnnexText.read(pdf);
        assertEquals(2, read.pages());
        List<AnnexText.Para> paras = AnnexText.paragraphs(read.text(), "Annex I");
        assertEquals(List.of("Annex I", "1", "2", "2.1", "3"), paras.stream().map(AnnexText.Para::no).toList());
        assertEquals("Annex I Format for reporting large exposures (TEST DATA)", paras.get(0).body());
        assertEquals("The NBFC shall report every large exposure in this format within 15 days of the end of the quarter.", paras.get(1).body(),
                "a line the PDF wrapped is joined");
        assertEquals("The report shall be signed by the Chief Compliance Officer and shall show:\n(a) the name of the borrower;\n(b) the amount of the exposure.",
                paras.get(2).body(), "clause markers keep their own lines, so clauses can be read");
        assertTrue(paras.stream().noneMatch(p -> p.body().matches(".*\\b[12]$")), "page numbers are dropped");
    }

    @Test
    void numbersOnlyStartAParagraphWhenTheyFollowOn() {
        String text = "1. The NBFC shall file the return.\nThe amounts are:\n2019 figures\n7) not a paragraph number\n2. Next paragraph.\n5 crore and above";
        List<AnnexText.Para> paras = AnnexText.paragraphs(text, "Annex II");
        assertEquals(List.of("1", "2"), paras.stream().map(AnnexText.Para::no).toList());
        assertTrue(paras.get(0).body().contains("7) not a paragraph number"), "7 does not follow 1");
        assertTrue(paras.get(1).body().endsWith("5 crore and above"), "a bare number is no paragraph number");
        assertEquals(List.of(), AnnexText.paragraphs("  \n ", "Annex II"));
    }

    @Test
    void aScannedPdfHasNoText() throws Exception {
        AnnexText.Read read = AnnexText.read(AnnexPdfFixture.blank());
        assertEquals(List.of(), AnnexText.paragraphs(read.text(), "Annex I"));
        assertFalse(AnnexText.isPdf("<html>".getBytes()));
    }

    @Test
    void annexLinksAreThePdfsTheirWordsNameAsAnnexes() {
        RbiPageParser.Ref annex1 = new RbiPageParser.Ref("Annex 1", "https://rbidocs.rbi.org.in/rdocs/content/pdfs/T_A1.pdf", "PDF", null);
        RbiPageParser.Ref sameAgain = new RbiPageParser.Ref("Annex I", "https://rbidocs.rbi.org.in/rdocs/content/pdfs/T_A1.pdf", "PDF", null);
        RbiPageParser.Ref annexure = new RbiPageParser.Ref("Annexure - II: Checklist", "https://rbidocs.rbi.org.in/rdocs/content/pdfs/T_A2.pdf", "PDF", null);
        RbiPageParser.Ref whole = new RbiPageParser.Ref("Annex", "https://rbidocs.rbi.org.in/rdocs/notification/PDFs/WHOLE.PDF", "PDF", null);
        RbiPageParser.Ref other = new RbiPageParser.Ref("Master Direction on KYC", "https://rbidocs.rbi.org.in/x.pdf", "PDF", null);
        RbiPageParser.Page page = new RbiPageParser.Page("T", null, null, "https://rbidocs.rbi.org.in/rdocs/notification/PDFs/WHOLE.PDF", null,
                null, List.of(new RbiPageParser.Chapter(null, List.of(new RbiPageParser.Para("2", null, "See Annex I.", List.of(sameAgain, annexure))))),
                List.of(annex1, whole, other));
        List<AnnexText.Link> links = AnnexText.links(page);
        assertEquals(List.of(new AnnexText.Link("Annex 1", annex1.url()), new AnnexText.Link("Annex II", annexure.url())), links,
                "each address once, under its first name; the page's own PDF and other PDFs are no annexes");
    }

    @Test
    void onlyRbisHostsAreRead() {
        assertTrue(RbiPageFetcher.allowedFile("https://rbidocs.rbi.org.in/rdocs/content/pdfs/A1.pdf"));
        assertTrue(RbiPageFetcher.allowedFile("https://www.rbi.org.in/x.pdf"));
        assertTrue(RbiPageFetcher.allowedFile("http://rbi.org.in/x.pdf"));
        assertFalse(RbiPageFetcher.allowedFile("https://rbidocs.rbi.org.in.example.com/a.pdf"));
        assertFalse(RbiPageFetcher.allowedFile("https://example.com/rbidocs.rbi.org.in/a.pdf"));
        assertFalse(RbiPageFetcher.allowedFile("ftp://rbidocs.rbi.org.in/a.pdf"));
        assertFalse(RbiPageFetcher.allowedFile("https://user@rbidocs.rbi.org.in/a.pdf"));
        assertFalse(RbiPageFetcher.allowedFile("https://rbidocs.rbi.org.in:8443/a.pdf"));
        assertFalse(RbiPageFetcher.allowedFile(null));
    }

    @Test
    void filesOverTheCapAreNotRead() throws Exception {
        assertEquals(100, body(-1, 100, 100).length, "exactly the cap is read");
        Exception over = assertThrows(java.util.concurrent.ExecutionException.class, () -> body(-1, 100, 101), "no length given: stops one byte past the cap");
        assertInstanceOf(RbiPageFetcher.TooLarge.class, over.getCause());
        Exception declared = assertThrows(java.util.concurrent.ExecutionException.class, () -> body(11L * 1024 * 1024, AnnexPdfs.MAX_BYTES, 10),
                "a declared length over 10 MB is refused before reading");
        assertInstanceOf(RbiPageFetcher.TooLarge.class, declared.getCause());
    }

    /** {@code bytes} bytes pushed through the capped body in chunks of 30, as the HTTP client would. */
    private static byte[] body(long declared, long cap, int bytes) throws Exception {
        RbiPageFetcher.CappedBody b = new RbiPageFetcher.CappedBody(declared, cap);
        boolean[] cancelled = {false};
        b.onSubscribe(new java.util.concurrent.Flow.Subscription() {
            @Override public void request(long n) {}
            @Override public void cancel() { cancelled[0] = true; }
        });
        for (int sent = 0; sent < bytes && !cancelled[0]; sent += 30)
            b.onNext(java.util.List.of(java.nio.ByteBuffer.wrap(new byte[Math.min(30, bytes - sent)])));
        if (!cancelled[0]) b.onComplete();
        return b.getBody().toCompletableFuture().get();
    }
}
