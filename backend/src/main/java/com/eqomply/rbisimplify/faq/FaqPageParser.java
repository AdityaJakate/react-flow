package com.eqomply.rbisimplify.faq;

import com.eqomply.rbisimplify.common.RbiDates;
import com.eqomply.rbisimplify.faq.TextBlocks.Block;
import com.eqomply.rbisimplify.faq.TextBlocks.Kind;
import com.eqomply.rbisimplify.faq.TextBlocks.Link;
import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads one RBI FAQ page (https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=...). The page shows "Date : Nov 11, 2026",
 * the FAQ's title, then the questions, each followed by its answer, sometimes under section headings ("A. Definitions"),
 * and sometimes annexes at the end. It goes by the text's shape, not by tags or classes:
 * <ul>
 *   <li>a question is a block that starts with a number ("14.", "Q12.", "Q.3)") and ends with "?"; RBI ends some
 *       questions with a full stop, so a numbered block carrying the next number in turn is a question too when it is
 *       set like the page's questions (same tag, class, boldness) and unlike its answers;</li>
 *   <li>a section heading is a short block starting "A. ", "B. " and so on that doesn't end like a sentence, or a
 *       heading tag;</li>
 *   <li>everything after a question up to the next question or heading is its answer: paragraphs joined by a blank
 *       line, list items on their own line starting with "• ";</li>
 *   <li>text before a section's first question (a note, a reference) belongs to no answer, and the questions end at an
 *       annex heading or the page's footer.</li>
 * </ul>
 * RBI's words are kept; only runs of spaces are collapsed.
 */
public final class FaqPageParser {
    private FaqPageParser() {}

    static final String BULLET = "• ";
    private static final Pattern NUMBER = Pattern.compile("^((?:Q\\.?\\s?)?(\\d{1,3}))[.)]\\s+\\S", Pattern.CASE_INSENSITIVE);
    private static final Pattern SECTION = Pattern.compile("^[A-Z]\\.\\s+\\S.{0,200}$");
    private static final Pattern DATE_LINE = Pattern.compile("^Date\\s*:\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ANNEX = Pattern.compile("^(annex(ure)?|appendix)\\b[\\s\\-–:]*([ivx]+|\\d+|[a-z])?\\b.{0,80}$", Pattern.CASE_INSENSITIVE);
    private static final Pattern FOOTER = Pattern.compile("^(Back to previous page|Last Updated On)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ID = Pattern.compile("[?&]id=(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern DIGITS = Pattern.compile("\\d+");

    public static FaqPage parse(String html, String url) {
        Document doc = Jsoup.parse(html, url);
        List<Block> blocks = TextBlocks.of(doc.body());
        int dateAt = indexOfDate(blocks);
        LocalDate issuedOn = dateAt < 0 ? null : RbiDates.firstDate(blocks.get(dateAt).text()).orElse(null);
        int titleAt = dateAt < 0 ? -1 : nextText(blocks, dateAt + 1);
        String title = titleAt < 0 ? null : blocks.get(titleAt).text();
        int start = titleAt < 0 ? 0 : titleAt + 1;
        return new FaqPage(externalId(url), url, title, issuedOn, pdfUrl(doc), items(blocks.subList(start, blocks.size())));
    }

    static String externalId(String url) {
        Matcher m = ID.matcher(url == null ? "" : url);
        return m.find() ? m.group(1) : null;
    }

    static List<ParsedFaqItem> items(List<Block> blocks) {
        Set<String> questionStyles = questionOnlyStyles(blocks);
        List<ParsedFaqItem> out = new ArrayList<>();
        Draft current = null;
        String section = null;
        Integer lastNumber = null;
        for (Block b : blocks) {
            String text = b.text();
            if (b.kind() == Kind.RULE) continue;
            if (FOOTER.matcher(text).find() || (current != null && ANNEX.matcher(text).matches())) break;
            Matcher n = NUMBER.matcher(text);
            Integer number = n.find() ? Integer.valueOf(n.group(2)) : null;
            boolean inTurn = number != null && number.equals(lastNumber == null ? 1 : lastNumber + 1) && questionStyles.contains(b.style());
            if (number != null && (text.endsWith("?") || inTurn)) {
                if (current != null) out.add(current.done());
                current = new Draft(n.group(1), section, b);
                lastNumber = number;
            } else if (b.kind() == Kind.HEADING || isSection(b)) {
                if (current != null) out.add(current.done());
                current = null;
                section = text;
                lastNumber = null;
            } else if (current != null) {
                current.add(b);
            }
        }
        if (current != null) out.add(current.done());
        return out;
    }

    /**
     * Where RBI's numbering skips on a page ("Q48 after Q46"): the usual sign that a question ending with a full stop,
     * set like the answers, was read into the answer before it. Numbering may run on across sections or restart at 1
     * in a new one. For the import's report, so an editor can look; nothing is guessed or moved.
     */
    static List<String> numberingGaps(List<ParsedFaqItem> items) {
        List<String> gaps = new ArrayList<>();
        Integer previous = null;
        String previousNo = null, previousSection = null;
        for (ParsedFaqItem it : items) {
            Matcher m = DIGITS.matcher(it.no() == null ? "" : it.no());
            if (!m.find()) continue;
            int n = Integer.parseInt(m.group());
            boolean newSection = previous != null && !Objects.equals(previousSection, it.section());
            boolean inTurn = previous == null ? n == 1 : n == previous + 1 || (newSection && n == 1);
            if (!inTurn) gaps.add(previousNo == null ? "starts at " + it.no() : it.no() + " after " + previousNo);
            previous = n; previousNo = it.no(); previousSection = it.section();
        }
        return gaps;
    }

    /** The styles of numbered blocks ending in "?" that no plain (unnumbered) paragraph has. */
    private static Set<String> questionOnlyStyles(List<Block> blocks) {
        Set<String> questions = new HashSet<>(), others = new HashSet<>();
        for (Block b : blocks) {
            if (b.kind() == Kind.RULE) continue;
            boolean numbered = NUMBER.matcher(b.text()).find();
            if (numbered && b.text().endsWith("?")) questions.add(b.style());
            else if (!numbered && !isSection(b)) others.add(b.style());
        }
        questions.removeAll(others);
        return questions;
    }

    /** "A. Definitions": a short lettered line that doesn't end like a sentence or a list point ("I. Banks may ..."). */
    private static boolean isSection(Block b) {
        return b.kind() == Kind.PARAGRAPH && SECTION.matcher(b.text()).matches() && !b.text().matches(".*[.;:,?]$");
    }

    private static int indexOfDate(List<Block> blocks) {
        for (int i = 0; i < blocks.size(); i++) {
            Matcher m = DATE_LINE.matcher(blocks.get(i).text());
            if (m.matches() && RbiDates.firstDate(m.group(1)).isPresent()) return i;
        }
        return -1;
    }

    private static int nextText(List<Block> blocks, int from) {
        for (int i = from; i < blocks.size(); i++) if (blocks.get(i).kind() != Kind.RULE && !blocks.get(i).text().isBlank()) return i;
        return -1;
    }

    private static String pdfUrl(Document doc) {
        Optional<Element> pdf = doc.select("a[href]").stream()
                .filter(a -> a.attr("href").toLowerCase().contains("/rdocs/faqs/") && a.attr("href").toLowerCase().endsWith(".pdf"))
                .findFirst();
        return pdf.map(a -> a.absUrl("href")).orElse(null);
    }

    /** A question being read, collecting its answer's blocks. */
    private static final class Draft {
        private final String no, section, question;
        private final List<FaqCitation> citations = new ArrayList<>();
        private final StringBuilder answer = new StringBuilder();

        Draft(String no, String section, Block q) {
            this.no = no.replaceAll("\\s+", ""); this.section = section; this.question = q.text();
            for (Link l : q.links()) citations.add(new FaqCitation(FaqCitation.QUESTION, l.start(), l.end(), l.url()));
        }

        void add(Block b) {
            boolean item = b.kind() == Kind.LIST_ITEM;
            if (!answer.isEmpty()) answer.append(item ? "\n" : "\n\n");
            if (item) answer.append(BULLET);
            int offset = answer.length();
            answer.append(b.text());
            for (Link l : b.links()) citations.add(new FaqCitation(FaqCitation.ANSWER, l.start() + offset, l.end() + offset, l.url()));
        }

        ParsedFaqItem done() {
            return new ParsedFaqItem(no, section, question, answer.toString(), List.copyOf(citations));
        }
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(26)
    public static final class Description extends PartDescription {
        public Description() {
            super("faq-page-parser", "RBI FAQ page reader",
                    "Read RBI's pages: the FAQ step, for each FAQ page.",
                    List.of(
                            "The line \"Date : Nov 11, 2026\" gives the FAQ's date, and the next line its title.",
                            "A question is a block that starts with a number (\"14.\", \"Q12.\", \"Q.3)\") and ends with \"?\". A numbered block that carries the next number in turn and is set like the page's other questions is a question too, because RBI ends some questions with a full stop.",
                            "A short line such as \"A. Definitions\" that doesn't end like a sentence, or a heading, starts a section.",
                            "Everything after a question, up to the next question or section, is its answer: paragraphs joined by a blank line, list items on their own line starting with \"• \".",
                            "Links in a question or answer are kept with where they are in the text.",
                            "RBI's words are kept. Only spacing is tidied."),
                    List.of(
                            "It goes by the text's shape, not by RBI's page code, so an unusual page can read a question into the answer before it. Gaps in the numbering are listed in the import report for an editor to look at. Nothing is guessed or moved.",
                            "A question without a number is read as part of the answer before it.",
                            "Reading stops at the first annex or at the page's footer, so annexes are not read.",
                            "Text before a section's first question, such as a note, belongs to no answer."));
        }
    }
}
