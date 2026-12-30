package com.eqomply.rbisimplify.ingest.rbi;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads one RBI document page (a Master Direction, a notification or a master circular) into its parts:
 * reference number, date, title, addressee, preamble, and the body split into chapters and numbered paragraphs.
 * Every piece of text it returns is RBI's own wording; nothing is rewritten.
 */
public final class RbiPageParser {

    public record Ref(String title, String url, String kind, String externalId) {}
    public record Para(String no, String heading, String body, List<Ref> refs) {}
    public record Chapter(String name, List<Para> paragraphs) {}
    public record Page(String title, String refNo, LocalDate issuedOn, String pdfUrl, String addressee,
                       String preamble, List<Chapter> chapters, List<Ref> refs) {
        public int paragraphCount() { return chapters.stream().mapToInt(c -> c.paragraphs().size()).sum(); }
        public boolean isEmpty() { return title == null && chapters.isEmpty(); }
    }

    static final Pattern CHAPTER = Pattern.compile("^chapter\\s*[-–—]?\\s*([ivxlc]+|\\d{1,2})\\b\\s*[:.\\-–—]?\\s*(.*)$", Pattern.CASE_INSENSITIVE);
    static final Pattern SECTION = Pattern.compile("^([A-Z])\\.\\s+(\\S.{0,150})$");
    /**
     * A numbered paragraph keeps its whole number: "12. Text", "12A. Text", "5.1 Text", "5.1. Text" and "5.1.2 Text".
     * A number with no dot inside it needs a full stop after it, so "5 crore ..." is not a paragraph.
     */
    static final Pattern NUMBERED = Pattern.compile(
            "^(\\d{1,3}[A-Z]{0,2}(?:\\.\\d{1,3}[A-Z]?){1,3})\\.?\\s+(\\S.*)$|^(\\d{1,3}[A-Z]{0,2})\\.\\s*(\\S.*)$", Pattern.DOTALL);
    static final Pattern REF_NO = Pattern.compile("^RBI/\\S+");
    static final Pattern DATE = Pattern.compile("^(January|February|March|April|May|June|July|August|September|October|November|December)\\s+\\d{1,2},\\s*\\d{4}$");
    static final Pattern SALUTATION = Pattern.compile("^(Madam|Dear Sir|Sir)\\b.*", Pattern.CASE_INSENSITIVE);
    static final Pattern SIGN_OFF = Pattern.compile("^(Yours faithfully|\\([^)]{3,60}\\)\\s*(Chief General Manager|General Manager|Executive Director|Deputy Governor|Governor|Principal Chief General Manager|Deputy General Manager|Assistant General Manager|Director|Chief Executive Officer)).*", Pattern.CASE_INSENSITIVE);
    /** An annex heading after the sign-off: "Annex", "Annex I", "Annexure - 2: Format", "Appendix A". */
    static final Pattern ANNEX = Pattern.compile("^(annex(?:ure)?|appendix)(?:\\s*[-–—]?\\s*([ivxlc]+|\\d{1,2}|[a-z])\\b)?\\s*[:.\\-–—]?\\s*(.*)$",
            Pattern.CASE_INSENSITIVE);
    static final Pattern RBI_ID = Pattern.compile("(BS_ViewMasDirections|NotificationUser|BS_ViewMasterCirculars|BS_CircularIndexDisplay)\\.aspx\\?(?:.*&)?[iI]d=(\\d+)");
    static final String FORMULA = "[A formula is shown as an image on RBI's page.]";

    private RbiPageParser() {}

    public static Page parse(String html, String baseUrl) {
        org.jsoup.nodes.Document doc = Jsoup.parse(html, baseUrl);
        Element scope = doc.selectFirst("main");
        if (scope == null) scope = doc.body();
        Element h2 = scope.selectFirst("h2");
        String title = h2 == null ? null : clean(h2.text());
        Element pdf = scope.selectFirst("a[href~=(?i)\\.pdf$]");
        String pdfUrl = pdf == null ? null : pdf.absUrl("href");
        Element cell = contentCell(scope);
        if (cell == null) return new Page(title, null, null, pdfUrl, null, null, List.of(), List.of());

        Builder b = new Builder(title);
        for (Element child : cell.children()) b.accept(child);
        return b.build(pdfUrl);
    }

    /** The table cell (or block) that holds the most paragraphs directly: that is where RBI puts the document text. */
    static Element contentCell(Element scope) {
        Element best = null;
        int bestCount = 1;
        for (Element e : scope.select("td, div")) {
            int n = 0;
            for (Element c : e.children()) if (c.tagName().equals("p")) n++;
            if (n > bestCount) { best = e; bestCount = n; }
        }
        return best;
    }

    private static final class Builder {
        final String title;
        String refNo; LocalDate issuedOn;
        final List<String> addressee = new ArrayList<>();
        boolean salutationSeen;
        final StringBuilder preamble = new StringBuilder();
        boolean inPreamble;
        final List<Chapter> chapters = new ArrayList<>();
        String chapterName;
        List<Para> paras = new ArrayList<>();
        String pendingHeading;
        String curNo, curHeading; StringBuilder curBody; List<Ref> curRefs;
        boolean signedOff;
        /** "Annex I" while reading an annex after the sign-off; null before. */
        String annexLabel;
        int annexCount;
        final Set<Ref> allRefs = new LinkedHashSet<>();
        boolean headerDone;

        Builder(String title) { this.title = title; }

        void accept(Element el) {
            String tag = el.tagName();
            if (signedOff) {
                // After the sign-off only an annex heading counts: the annex is read as its own chapter.
                if (tag.equals("p") || tag.equals("div") || tag.matches("h[1-6]")) annexHeading(text(el));
                return;
            }
            if (tag.equals("table")) { table(el); return; }
            if (tag.equals("ul") || tag.equals("ol")) {
                for (Element li : el.select("> li")) line(text(li), refs(li));
                return;
            }
            if (!tag.equals("p") && !tag.equals("div") && !tag.matches("h[1-6]")) return;
            String t = text(el);
            if (t.isEmpty()) {
                if (!el.select("img").isEmpty()) line(FORMULA, List.of());
                return;
            }
            line(t, refs(el));
        }

        void table(Element t) {
            String all = clean(t.text());
            if (all.toLowerCase(Locale.ROOT).startsWith("table of contents")) return;
            List<String> rows = new ArrayList<>();
            for (Element tr : t.select("tr")) {
                List<String> cells = new ArrayList<>();
                for (Element td : tr.select("> td, > th")) cells.add(clean(td.text()));
                String row = String.join(" | ", cells).trim();
                if (!row.replace("|", "").isBlank()) rows.add(row);
            }
            if (!rows.isEmpty()) appendToCurrent(String.join("\n", rows), refs(t));
        }

        void line(String t, List<Ref> refs) {
            allRefs.addAll(refs);
            if (!headerDone) {
                if (refNo == null && REF_NO.matcher(t).find()) { refNo = t; return; }
                if (issuedOn == null && DATE.matcher(t).matches()) { issuedOn = date(t); return; }
                if (title != null && same(t, title)) { return; }
                if (SALUTATION.matcher(t).matches()) { salutationSeen = true; headerDone = true; return; }
                if (!salutationSeen && (t.startsWith("All ") || t.startsWith("The Chairman") || t.startsWith("The Chief")
                        || t.startsWith("The Managing") || t.startsWith("Chairman") || t.startsWith("The Chief Executive"))) {
                    addressee.add(t); return;
                }
                headerDone = true;
            }
            if (SIGN_OFF.matcher(t).matches()) { signedOff = true; return; }
            if (annexLabel != null && annexHeading(t)) return;
            if (t.equalsIgnoreCase("Introduction")) { inPreamble = true; return; }
            Matcher ch = CHAPTER.matcher(t);
            if (ch.matches() && t.length() < 160) {
                startChapter(chapterTitle(ch.group(1), ch.group(2)));
                return;
            }
            Matcher sec = SECTION.matcher(t);
            if (sec.matches() && !t.endsWith(".") && !t.endsWith(";") && !t.endsWith(":")) {
                finishPara();
                pendingHeading = t;
                inPreamble = false;
                return;
            }
            Matcher num = NUMBERED.matcher(t);
            if (num.matches()) {
                inPreamble = false;
                finishPara();
                curNo = num.group(1) != null ? num.group(1) : num.group(3);
                curHeading = pendingHeading; pendingHeading = null;
                curBody = new StringBuilder(num.group(1) != null ? num.group(2) : num.group(4));
                curRefs = new ArrayList<>(refs);
                return;
            }
            if (inPreamble && curBody == null && chapterName == null) {
                if (preamble.length() > 0) preamble.append("\n\n");
                preamble.append(t);
                return;
            }
            appendToCurrent(t, refs);
        }

        /** Starts an annex chapter when {@code t} is an annex heading; true when it was. */
        boolean annexHeading(String t) {
            if (t.isEmpty() || t.length() >= 160) return false;
            Matcher m = ANNEX.matcher(t);
            if (!m.matches()) return false;
            String rest = clean(m.group(3));
            // "Annex to circular dated ..." is a heading too; a sentence that only mentions an annex is not.
            if (rest.endsWith(".") && rest.length() > 60) return false;
            annexCount++;
            String no = m.group(2) == null ? String.valueOf(annexCount) : m.group(2).toUpperCase(Locale.ROOT);
            annexLabel = "Annex " + no;
            startChapter(rest.isEmpty() ? annexLabel : annexLabel + ": " + rest);
            signedOff = false;
            headerDone = true;
            return true;
        }

        void appendToCurrent(String t, List<Ref> refs) {
            allRefs.addAll(refs);
            if (curBody == null) {
                // Unnumbered annex text is cited by the annex's own name, as RBI's other texts cite it.
                curNo = annexLabel != null ? annexLabel : "";
                curHeading = pendingHeading; pendingHeading = null;
                curBody = new StringBuilder(t);
                curRefs = new ArrayList<>(refs);
                return;
            }
            curBody.append("\n\n").append(t);
            for (Ref r : refs) if (!curRefs.contains(r)) curRefs.add(r);
        }

        void finishPara() {
            if (curBody != null) paras.add(new Para(curNo, curHeading, curBody.toString(), List.copyOf(curRefs)));
            curBody = null; curNo = null; curHeading = null; curRefs = null;
        }

        void startChapter(String name) {
            finishPara();
            pendingHeading = null;
            if (!paras.isEmpty() || chapterName != null) chapters.add(new Chapter(chapterName == null ? "Opening text" : chapterName, paras));
            paras = new ArrayList<>();
            chapterName = name;
            inPreamble = false;
        }

        Page build(String pdfUrl) {
            finishPara();
            if (!paras.isEmpty() || chapterName != null) chapters.add(new Chapter(chapterName == null ? "Text" : chapterName, paras));
            List<Chapter> out = new ArrayList<>();
            for (Chapter c : chapters) out.add(new Chapter(c.name(), numberLoose(c.paragraphs())));
            return new Page(title, refNo, issuedOn, pdfUrl, addressee.isEmpty() ? null : String.join("\n", addressee),
                    preamble.length() == 0 ? null : preamble.toString(), out, List.copyOf(allRefs));
        }
    }

    /**
     * RBI often leaves the first paragraph of a notification unnumbered and starts counting at 2.
     * Such a paragraph is paragraph 1; any other unnumbered text keeps an empty number.
     */
    static List<Para> numberLoose(List<Para> ps) {
        List<Para> out = new ArrayList<>(ps);
        if (out.size() > 1 && out.get(0).no().isEmpty() && "2".equals(out.get(1).no())) {
            Para p = out.get(0);
            out.set(0, new Para("1", p.heading(), p.body(), p.refs()));
        }
        return out;
    }

    static String chapterTitle(String num, String rest) {
        String n = num.toUpperCase(Locale.ROOT);
        String r = clean(rest);
        return r.isEmpty() ? "Chapter " + n : "Chapter " + n + ": " + r;
    }

    static List<Ref> refs(Element el) {
        List<Ref> out = new ArrayList<>();
        for (Element a : el.select("a[href]")) {
            String href = a.absUrl("href");
            if (href.isEmpty() || href.contains("#") && !href.contains("aspx")) continue;
            Matcher m = RBI_ID.matcher(href);
            String kind = null, id = null;
            if (m.find()) {
                id = m.group(2);
                kind = switch (m.group(1)) {
                    case "BS_ViewMasDirections" -> "Master Direction";
                    case "BS_ViewMasterCirculars" -> "Master Circular";
                    default -> "Notification";
                };
            } else if (href.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
                kind = "PDF";
            } else continue;
            String t = clean(a.text());
            out.add(new Ref(t.isEmpty() ? null : t, href, kind, id));
        }
        return out;
    }

    /** Text of an element with line breaks kept as spaces, subscripts and superscripts kept inline. */
    static String text(Element el) {
        StringBuilder sb = new StringBuilder();
        for (Node n : el.childNodes()) collect(n, sb);
        return clean(sb.toString());
    }

    private static void collect(Node n, StringBuilder sb) {
        if (n instanceof TextNode tn) { sb.append(tn.getWholeText()); return; }
        if (n instanceof Element e) {
            if (e.tagName().equals("br")) { sb.append(' '); return; }
            if (e.tagName().equals("img")) return;
            for (Node c : e.childNodes()) collect(c, sb);
        }
    }

    static String clean(String s) {
        if (s == null) return "";
        return s.replace(' ', ' ').replaceAll("[ \\t\\r\\n]+", " ").trim();
    }

    static boolean same(String a, String b) {
        return clean(a).replace('–', '-').equalsIgnoreCase(clean(b).replace('–', '-'));
    }

    static LocalDate date(String t) {
        try { return LocalDate.parse(t.replaceAll("\\s+", " ").replace(", ", ","), DateTimeFormatter.ofPattern("MMMM d,yyyy", Locale.ENGLISH)); }
        catch (DateTimeParseException e) { return null; }
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(10)
    public static final class Description extends PartDescription {
        public Description() {
            super("rbi-page-parser", "RBI page reader",
                    "Read RBI's pages: the full text of each document, and each new notification.",
                    List.of(
                            "The text is taken from the table cell or block on the page that holds the most paragraphs: that is where RBI puts a document's text.",
                            "The title is the page's main heading, and the PDF is the first link to a PDF.",
                            "Before the salutation (\"Madam\", \"Dear Sir\"), a line starting \"RBI/\" is the reference number, a line such as \"April 1, 2026\" is the issue date, and lines starting \"All\", \"The Chairman\" or \"The Chief\" name who it is addressed to.",
                            "A line such as \"Chapter II: Definitions\" starts a chapter. A short line such as \"A. Scope\" that doesn't end with a full stop becomes the heading of the next paragraph.",
                            "A line starting with a number and a full stop, such as \"12. ...\" or \"12A. ...\", starts a paragraph, and so does a dotted number such as \"5.1 ...\" or \"5.1.2 ...\". The paragraph keeps its whole number. Every line after it belongs to it until the next numbered line.",
                            "Text after a line that says only \"Introduction\", before the first numbered paragraph, is the preamble.",
                            "Tables are kept as rows of cells joined by \" | \". A table of contents is left out.",
                            "When the first paragraph has no number and the next one is 2, the first one becomes paragraph 1.",
                            "Reading stops at the sign-off: \"Yours faithfully\", or a name in brackets followed by an RBI rank.",
                            "After the sign-off, a heading such as \"Annex\", \"Annex I\", \"Annexure 2\" or \"Appendix A\" starts reading again: each annex is its own chapter, named \"Annex I\" (with its title when the heading gives one), with its own paragraphs until the next annex or sign-off. Annex text with no number of its own is cited by the annex's name, such as \"Annex I\".",
                            "Links to other Master Directions, Master Circulars, notifications and PDFs are kept with the paragraph they are in.",
                            "RBI's wording is kept as it is. Only spacing is tidied."),
                    List.of(
                            "A formula that RBI shows as a picture is replaced by a note saying so. The formula itself is not read.",
                            "Sub-paragraphs such as (a) or (i) are not split out: they stay inside their numbered paragraph.",
                            "A line that starts with a decimal figure, such as \"2.5 per cent ...\", is read as a paragraph numbered 2.5.",
                            "Paragraphs stored before dotted numbers were kept whole may still read \"5.1\" as paragraph 5 until the document is imported again.",
                            "Text that RBI puts outside the main text block, such as a side box, is not read. An annex laid out in a separate block from the circular is not read either.",
                            "An annex heading before the sign-off is read as an ordinary line of the text.",
                            "A page laid out unlike RBI's usual document pages can come out with no paragraphs. The import then records \"No text on page\".",
                            "Only dates written like \"April 1, 2026\" are read as the issue date."));
        }
    }
}
