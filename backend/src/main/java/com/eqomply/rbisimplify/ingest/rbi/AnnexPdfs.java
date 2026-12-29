package com.eqomply.rbisimplify.ingest.rbi;

import com.eqomply.rbisimplify.document.Chapter;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.document.Paragraph;
import com.eqomply.rbisimplify.obligation.ParagraphIndex;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;

/**
 * Reads the annexes a document's page links as PDFs into the document, each as a chapter "Annex <label>" of its own
 * ({@link AnnexText}). Only RBI's hosts, at most 10 MB a file, one request at a time with the import's pause between.
 * Never fails the import: every outcome, a failure too, is kept in document_annex and logged.
 */
@Service
public class AnnexPdfs {
    private static final Logger log = LoggerFactory.getLogger(AnnexPdfs.class);
    /** The largest annex PDF read. */
    public static final long MAX_BYTES = 10L * 1024 * 1024;

    static final String LOADED = "Loaded", IN_PAGE = "In the page", NO_TEXT = "No text", TOO_LARGE = "Too large",
            NOT_ALLOWED = "Not allowed", FAILED = "Failed";

    private final RbiPageFetcher fetcher;
    private final DocumentRepository documents;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ObjectMapper json = new ObjectMapper();

    public AnnexPdfs(RbiPageFetcher fetcher, DocumentRepository documents, JdbcTemplate jdbc, TransactionTemplate tx) {
        this.fetcher = fetcher; this.documents = documents; this.jdbc = jdbc; this.tx = tx;
    }

    /** What reading one document's annexes did: links found, annexes loaded now, skipped (done before or in the page), failed. */
    public record Report(int links, int loaded, int skipped, int failed, List<String> errors) {
        public static final Report NONE = new Report(0, 0, 0, 0, List.of());

        public Report plus(Report o) {
            List<String> e = new ArrayList<>(errors);
            e.addAll(o.errors);
            return new Report(links + o.links, loaded + o.loaded, skipped + o.skipped, failed + o.failed, e.size() > 20 ? e.subList(0, 20) : e);
        }
    }

    /**
     * Reads the page's annex PDFs not read yet into document {@code documentId}. Call it outside a transaction, after the
     * document's own text is stored. Annexes already loaded, or held by the page's own text, are skipped.
     */
    public Report read(long documentId, RbiPageParser.Page page) throws InterruptedException {
        List<AnnexText.Link> links = AnnexText.links(page);
        if (links.isEmpty()) return Report.NONE;
        Map<String, String> done = new HashMap<>();
        jdbc.query("select url, text_status from document_annex where document_id = ?", rs -> { done.put(rs.getString(1), rs.getString(2)); }, documentId);
        Set<String> inPage = tx.execute(s -> documents.findById(documentId).map(AnnexPdfs::annexChapters).orElse(Set.of()));
        int loaded = 0, skipped = 0, failed = 0;
        List<String> errors = new ArrayList<>();
        boolean first = true;
        for (AnnexText.Link link : links) {
            String was = done.get(link.url());
            // Read, in the page, not RBI's, too large or scanned: fetching the same address again would give the same.
            if (LOADED.equals(was) || IN_PAGE.equals(was) || NOT_ALLOWED.equals(was) || TOO_LARGE.equals(was) || NO_TEXT.equals(was)) {
                skipped++;
                continue;
            }
            if (inPage != null && inPage.contains(link.label().toLowerCase(Locale.ROOT))) {
                record(documentId, link, IN_PAGE, null, null, null, null, null);
                skipped++;
                continue;
            }
            if (!RbiPageFetcher.allowedFile(link.url())) {
                record(documentId, link, NOT_ALLOWED, null, null, null, null, "Not one of RBI's hosts.");
                failed++;
                errors.add(link.label() + ": not one of RBI's hosts");
                continue;
            }
            if (!first) fetcher.pause();
            first = false;
            String outcome = readOne(documentId, link);
            if (LOADED.equals(outcome)) loaded++;
            else { failed++; errors.add(link.label() + ": " + outcome); }
        }
        return new Report(links.size(), loaded, skipped, failed, errors);
    }

    /** One annex: fetched, read and stored, or the reason it wasn't. Never throws. */
    private String readOne(long documentId, AnnexText.Link link) {
        byte[] bytes;
        try {
            bytes = fetcher.fetchFile(link.url(), MAX_BYTES);
        } catch (RbiPageFetcher.TooLarge e) {
            record(documentId, link, TOO_LARGE, null, null, null, null, e.getMessage());
            return TOO_LARGE;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            record(documentId, link, FAILED, null, null, null, null, "Stopped.");
            return FAILED;
        } catch (Exception e) {
            String why = why(e);
            log.warn("Annex {} of document {} could not be fetched: {}", link.url(), documentId, why);
            record(documentId, link, FAILED, null, null, null, null, why);
            return "failed: " + why;
        }
        try {
            if (!AnnexText.isPdf(bytes)) {
                record(documentId, link, FAILED, null, bytes.length, null, null, "The file is not a PDF.");
                return "failed: not a PDF";
            }
            AnnexText.Read read = AnnexText.read(bytes);
            List<AnnexText.Para> paras = AnnexText.paragraphs(read.text(), link.label());
            if (paras.isEmpty()) {
                record(documentId, link, NO_TEXT, null, bytes.length, read.pages(), 0, "The PDF has no text to read (it may be scanned).");
                return NO_TEXT;
            }
            String code = tx.execute(s -> store(documentId, link, paras));
            record(documentId, link, LOADED, code, bytes.length, read.pages(), paras.size(), null);
            return LOADED;
        } catch (Exception e) {
            String why = why(e);
            log.warn("Annex {} of document {} could not be read: {}", link.url(), documentId, why);
            record(documentId, link, FAILED, null, bytes.length, null, null, why);
            return "failed: " + why;
        }
    }

    /** The annex as a new chapter after the document's others; its code. */
    private String store(long documentId, AnnexText.Link link, List<AnnexText.Para> paras) {
        Document d = documents.findById(documentId).orElseThrow();
        int n = 1;
        Set<String> codes = new HashSet<>();
        int sort = 0;
        for (Chapter c : d.chapters) { codes.add(c.code); sort = Math.max(sort, c.sortOrder); }
        while (codes.contains("a" + n)) n++;
        Chapter c = new Chapter();
        c.document = d; c.code = "a" + n; c.name = link.label(); c.sortOrder = sort + 1;
        int pi = 0;
        for (AnnexText.Para ap : paras) {
            Paragraph p = new Paragraph();
            p.chapter = c; p.document = d; p.sortOrder = ++pi;
            p.no = ap.no().length() > 60 ? ap.no().substring(0, 60) : ap.no();
            p.body = ap.body();
            p.history = json.createArrayNode();
            p.refs = new ArrayList<>();
            c.paragraphs.add(p);
        }
        d.chapters.add(c);
        documents.save(d);
        return c.code;
    }

    /** The annex labels the document's own chapters already hold, lower case ("annex i"). */
    static Set<String> annexChapters(Document d) {
        Set<String> out = new HashSet<>();
        for (Chapter c : d.chapters) {
            String label = ParagraphIndex.annexLabel(c.name);
            if (label != null) out.add(label.toLowerCase(Locale.ROOT).replace("annexure", "annex"));
        }
        return out;
    }

    private void record(long documentId, AnnexText.Link link, String status, String chapterCode, Integer bytes, Integer pages,
                        Integer paragraphs, String error) {
        String url = link.url().length() > 1000 ? link.url().substring(0, 1000) : link.url();
        String err = error == null ? null : error.length() > 300 ? error.substring(0, 300) : error;
        jdbc.update("""
                insert into document_annex (document_id, label, url, text_status, chapter_code, bytes, pages, paragraphs, error, fetched_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, now())
                on conflict (document_id, url) do update set label = excluded.label, text_status = excluded.text_status,
                  chapter_code = excluded.chapter_code, bytes = excluded.bytes, pages = excluded.pages, paragraphs = excluded.paragraphs,
                  error = excluded.error, fetched_at = excluded.fetched_at""",
                documentId, link.label(), url, status, chapterCode, bytes, pages, paragraphs, err);
    }

    private static String why(Exception e) {
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return m.length() > 250 ? m.substring(0, 250) : m;
    }
}
