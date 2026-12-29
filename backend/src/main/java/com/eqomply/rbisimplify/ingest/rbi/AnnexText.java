package com.eqomply.rbisimplify.ingest.rbi;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Annexes that RBI's page links as PDFs: which links are annexes ({@link #links}), the text of a PDF ({@link #read}) and
 * that text split into paragraphs at its numbered lines ({@link #paragraphs}). RBI's words are kept as the PDF holds
 * them; only line breaks a PDF puts inside a sentence are joined. Pure, apart from PDFBox reading the bytes.
 */
public final class AnnexText {
    private AnnexText() {}

    /** The most text kept from one annex, so a huge table can't fill the database. */
    public static final int MAX_CHARS = 200_000;

    /** A linked annex: its label as the page names it ("Annex I", "Annex 2", "Appendix A") and the PDF's address. */
    public record Link(String label, String url) {}

    /** One paragraph of an annex: its number as printed ("3", "3.1"), or the annex's label for text before any number. */
    public record Para(String no, String body) {}

    /** What a PDF held: its text and its page count. */
    public record Read(String text, int pages) {}

    private static final Pattern ANNEX_LINK = Pattern.compile(
            "^(annex(?:ure)?|appendix)\\s*[-\u2013\u2014]?\\s*([ivxlc]+|\\d{1,2}|[a-z])\\b", Pattern.CASE_INSENSITIVE);

    /**
     * The PDF links on the page whose words name an annex ("Annex I", "Annexure - 2", "Appendix A"), each address once
     * (the first name it is linked under), the page's own PDF of the whole document left out.
     */
    public static List<Link> links(RbiPageParser.Page page) {
        List<RbiPageParser.Ref> refs = new ArrayList<>(page.refs() == null ? List.of() : page.refs());
        for (RbiPageParser.Chapter c : page.chapters()) for (RbiPageParser.Para p : c.paragraphs()) refs.addAll(p.refs());
        Map<String, Link> byUrl = new LinkedHashMap<>();
        for (RbiPageParser.Ref r : refs) {
            if (!"PDF".equals(r.kind()) || r.url() == null || r.title() == null) continue;
            if (r.url().equalsIgnoreCase(Objects.toString(page.pdfUrl(), ""))) continue;
            String label = label(r.title());
            if (label != null) byUrl.putIfAbsent(r.url(), new Link(label, r.url()));
        }
        return List.copyOf(byUrl.values());
    }

    /** "Annex I" for link words "Annex I" or "annex - i: Format"; null when they name no annex. */
    static String label(String words) {
        Matcher m = ANNEX_LINK.matcher(words.strip());
        if (!m.find()) return null;
        String w = m.group(1).toLowerCase(Locale.ROOT);
        String word = w.startsWith("appendix") ? "Appendix" : "Annex";
        return word + " " + m.group(2).toUpperCase(Locale.ROOT);
    }

    /** True when the bytes are a PDF file. */
    public static boolean isPdf(byte[] bytes) {
        return bytes != null && bytes.length > 4 && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F';
    }

    /** The most pages read from one annex: a longer PDF is a form book or a table dump, not an annex to cite paragraph by paragraph. */
    public static final int MAX_PAGES = 300;
    /** Memory PDFBox may use for one PDF's decoded streams before it spills to a temporary file. */
    static final long PDF_MEMORY = 32L * 1024 * 1024;

    /**
     * The PDF's text in reading order, with "\n" between lines: at most {@link #MAX_PAGES} pages, PDFBox's decoded streams
     * kept in memory up to {@link #PDF_MEMORY} and in a temporary file beyond it, so a small file that unpacks to a great
     * deal can't fill the server's memory.
     */
    public static Read read(byte[] pdf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf, "", null, null, org.apache.pdfbox.io.MemoryUsageSetting.setupMixed(PDF_MEMORY).streamCache)) {
            PDFTextStripper strip = new PDFTextStripper();
            strip.setSortByPosition(true);
            strip.setLineSeparator("\n");
            strip.setEndPage(MAX_PAGES);
            String text = strip.getText(doc);
            return new Read(text == null ? "" : text, doc.getNumberOfPages());
        }
    }

    /** "3. Text", "3) Text", "3.1 Text", "3.1. Text": a numbered line. A bare "3 Text" isn't one (it may be a figure). */
    private static final Pattern NUMBERED = Pattern.compile("^(\\d{1,3})((?:\\.\\d{1,3}){0,3})(?:(\\.)|\\))?\\s+(\\S.*)$");
    private static final Pattern MARKER = Pattern.compile("^(?:\\(([0-9]{1,3}|[a-z]{1,4}|[A-Z])\\)|([a-z]{1,2}|[ivx]{1,6})[.)])\\s");
    private static final Pattern PAGE_NUMBER = Pattern.compile("^(?:page\\s*)?\\d{1,4}(?:\\s*(?:of|/)\\s*\\d{1,4})?$|^-\\s*\\d{1,4}\\s*-$",
            Pattern.CASE_INSENSITIVE);

    /**
     * The annex's text as paragraphs. A line starting with a number ("3.", "3)", "3.1") starts a paragraph when the
     * number follows on from the last one (the same or the next top number); any other line belongs to the paragraph
     * before it, a clause marker such as "(a)" on a line of its own. Text before the first number is a paragraph
     * numbered with the annex's label. Page numbers are dropped.
     */
    public static List<Para> paragraphs(String text, String annexLabel) {
        List<Para> out = new ArrayList<>();
        if (text == null || text.isBlank()) return out;
        String no = annexLabel;
        StringBuilder body = new StringBuilder();
        int lastTop = 0;
        int chars = 0;
        for (String raw : text.replace("\r", "").split("\n")) {
            String t = raw.replace('\u00a0', ' ').strip();
            if (t.isEmpty() || PAGE_NUMBER.matcher(t).matches()) continue;
            chars += t.length();
            if (chars > MAX_CHARS) break;
            Matcher m = NUMBERED.matcher(t);
            boolean marked = m.matches() && (m.group(3) != null || !m.group(2).isEmpty() || t.charAt(m.end(1) + m.group(2).length()) == ')');
            if (marked) {
                int top = Integer.parseInt(m.group(1));
                boolean follows = lastTop == 0 ? top <= 3 : top == lastTop || top == lastTop + 1;
                if (follows) {
                    flush(out, no, body);
                    no = m.group(1) + m.group(2);
                    lastTop = top;
                    body.append(m.group(4));
                    continue;
                }
            }
            if (body.length() == 0) body.append(t);
            else if (MARKER.matcher(t).find()) body.append('\n').append(t);
            else {
                char last = body.charAt(body.length() - 1);
                body.append(last == ':' || last == ';' ? '\n' : ' ').append(t);
            }
        }
        flush(out, no, body);
        return out;
    }

    private static void flush(List<Para> out, String no, StringBuilder body) {
        String b = body.toString().strip();
        body.setLength(0);
        if (!b.isEmpty()) out.add(new Para(no, b));
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(52)
    public static final class Description extends PartDescription {
        public Description() {
            super("annex-pdfs", "Annexes linked as PDFs",
                    "The RBI import, after a document's text is read, and Read RBI's page again (reread-rbi-text).",
                    List.of(
                            "A link to a PDF on a document's page whose words name an annex (\"Annex I\", \"Annexure - 2\", \"Appendix A\") is that annex. Each address is read once; the page's own PDF of the whole document is not an annex.",
                            "Only files on RBI's own hosts are read: rbi.org.in, www.rbi.org.in and rbidocs.rbi.org.in, each redirect checked the same way (three at most). A file over 10 MB is not read: the download stops as soon as it passes 10 MB. A file that doesn't arrive within 90 seconds is a failure. At most 300 pages of one PDF are read.",
                            "An annex the page's own text already holds (a chapter with the same label) is not read again from the PDF.",
                            "The PDF's text is split into paragraphs at numbered lines (\"3.\", \"3)\", \"3.1\") when the number follows on from the last one; other lines belong to the paragraph before. Text before the first number is a paragraph numbered with the annex's label. Page numbers are dropped.",
                            "Each annex becomes a chapter of its own, named by its label (\"Annex I\"), after the document's other chapters, and its paragraphs are cited as \"Annex I/3\" and shown as \"Annex I, 3\". Its paragraphs get versions like any other.",
                            "How each annex went is kept: loaded, already in the page, no text (a scanned PDF), too large, not on RBI's hosts, or failed with the reason. A failure never stops the import; the next reading of the page tries a failed one again (not one that was too large or had no text)."),
                    List.of(
                            "A scanned annex has no text to read; it is recorded as \"No text\" and needs an editor.",
                            "Tables come out as lines of text, row by row; a cell that wraps may be joined to the next.",
                            "A bare number at a line start (\"3 Text\") is not read as a paragraph number, since it may be a figure in a table.",
                            "\"Read RBI's page again\" counts an annex's paragraphs as missing on the page, since they are in the PDF; they are kept."));
        }
    }
}
