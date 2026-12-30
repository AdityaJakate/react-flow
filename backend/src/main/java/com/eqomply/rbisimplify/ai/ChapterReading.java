package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.document.Chapter;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.Paragraph;
import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.eqomply.rbisimplify.obligation.ParagraphIndex;
import com.eqomply.rbisimplify.obligation.QuoteSpan;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Pattern;

/**
 * How a long document is read: one chapter per AI call, with the Preliminary chapter (short title, commencement,
 * applicability, definitions) sent first in every call as the same leading text, so the provider can cache it and
 * the AI knows the terms and who is covered. A document with one chapter that fits in {@code chunkChars} is read in
 * one call, as before. A chapter longer than {@code chunkChars} is split between paragraphs. Pure.
 */
public final class ChapterReading {
    private ChapterReading() {}

    /** The default size of one part, in characters of RBI's text. */
    public static final int DEFAULT_CHUNK_CHARS = 60_000;

    /** A chapter named like this is preliminary, wherever it comes; the first chapter always is. */
    static final Pattern PRELIMINARY = Pattern.compile("\\b(prelimin\\w*|introduct\\w*|definitions?|interpretations?)\\b", Pattern.CASE_INSENSITIVE);

    /** The instructions added to the system prompt when a document is read in parts. */
    static final String PARTS_SYSTEM = """


            Long documents are sent one part at a time. Each message starts with the document's preliminary text (short \
            title, commencement, applicability and definitions) inside <preliminary_text>, then one part inside <part>. Use \
            the preliminary text to understand terms and who is covered, but take obligations and penalties only from the \
            part, citing its [Para ...] labels. When the part is the preliminary text itself, take them from it.""";

    /** One call's share of the document. {@code text}: its paragraphs as labelled for the AI. */
    public record Part(String label, String text, boolean preliminary) {}

    /**
     * A document's reading: {@code whole} is the one prompt of a document read in one call (and {@code parts} is
     * empty); otherwise {@code prefix} is sent before each part.
     */
    public record Plan(String whole, String prefix, List<Part> parts) {
        public boolean inParts() { return whole == null; }

        /** The prompt of each call, in order. */
        public List<String> prompts() {
            if (whole != null) return List.of(whole);
            List<String> out = new ArrayList<>();
            for (int i = 0; i < parts.size(); i++) out.add(prompt(this, i));
            return out;
        }

        /** The fingerprint of everything sent: the whole prompt, or every part's prompt in order. */
        public String inputSha() {
            return QuoteSpan.sha(String.join("\n\u0000\n", prompts()));
        }

        /** How many calls the reading takes. */
        public int calls() { return whole != null ? 1 : parts.size(); }
    }

    /** True for the first chapter, and for any chapter whose name says preliminary, introduction or definitions. */
    public static boolean preliminary(int index, String name) {
        return index == 0 || name != null && PRELIMINARY.matcher(name).find();
    }

    /**
     * How {@code d} is read, or null when there is nothing for the AI to read (an editor wrote it up, or it has no
     * paragraphs).
     */
    public static Plan plan(Document d, int chunkChars) {
        String whole = AiSimplifyService.prompt(d);
        if (whole == null) return null;
        int size = Math.max(1000, chunkChars);
        if (d.chapters.size() <= 1 && whole.length() <= size) return new Plan(whole, null, List.of());

        ParagraphIndex index = ParagraphIndex.of(d);
        String intro = d.preamble != null && !d.preamble.isBlank() ? "[Para Intro]\n" + d.preamble.strip() + "\n\n" : "";
        List<Part> parts = new ArrayList<>();
        StringBuilder preliminaryText = new StringBuilder(intro);
        List<Chapter> rest = new ArrayList<>();
        if (d.chapters.size() > 1) {
            for (int i = 0; i < d.chapters.size(); i++) {
                Chapter c = d.chapters.get(i);
                if (preliminary(i, c.name)) preliminaryText.append(chapterText(c, index));
                else rest.add(c);
            }
            parts.addAll(split("Preliminary", preliminaryText.toString(), size, true));
        } else {
            rest.addAll(d.chapters);
        }
        String prefixText = d.chapters.size() > 1 ? preliminaryText.toString() : intro;
        for (Chapter c : rest) {
            String label = c.name == null || c.name.isBlank() ? "Chapter " + (d.chapters.indexOf(c) + 1) : c.name.strip();
            List<String> pieces = pieces(c, index, size);
            // A single chapter's first part carries the opening text, which the prefix repeats.
            if (d.chapters.size() <= 1 && !intro.isEmpty() && !pieces.isEmpty()) pieces.set(0, intro + pieces.get(0));
            for (int i = 0; i < pieces.size(); i++) {
                String l = pieces.size() == 1 ? label : label + " (part " + (i + 1) + " of " + pieces.size() + ")";
                parts.add(new Part(l, pieces.get(i), false));
            }
        }
        parts.removeIf(p -> p.text().isBlank());
        if (parts.isEmpty()) return new Plan(whole, null, List.of());
        StringBuilder prefix = new StringBuilder(header(d));
        prefix.append("\n<preliminary_text>\n");
        if (prefixText.length() <= size / 2) prefix.append(prefixText);
        else prefix.append(intro).append("(The preliminary chapters are too long to repeat with each part. They are read as their own part.)\n\n");
        prefix.append("</preliminary_text>\n");
        return new Plan(null, prefix.toString(), List.copyOf(parts));
    }

    /** The prompt of part {@code i}: the same prefix every time, then the part, then what to do with it. */
    static String prompt(Plan plan, int i) {
        Part p = plan.parts().get(i);
        int n = i + 1, of = plan.parts().size();
        String summary = i == 0
                ? "For the summary, write 3 to 6 sentences on the whole document as far as the preliminary text and this part show: what it is, who it covers, what it asks and from when."
                : "For the summary, write at most 2 sentences on what this part asks. Leave whatChanged empty unless this part says what the document changes.";
        return plan.prefix() + "\n<part label=\"" + p.label().replace("\"", "'") + "\" number=\"" + n + "\" of=\"" + of + "\">\n"
                + p.text() + "</part>\n\nRead part " + n + " of " + of + " of this document. Take obligations and penalties only from the part"
                + (p.preliminary() ? " (here, the preliminary text itself)" : "") + ", at most " + AiSimplifyService.MAX_OBLIGATIONS
                + " obligations, most important first. " + summary;
    }

    /**
     * One answer from all the parts' answers, in part order: the first part's summary, then the first sentence of each
     * later part, at most 8; the first "what changed" that says something; the penalties, each once; and the duties,
     * each once (same title and citation). Each part's duties are already within its own limit.
     */
    public static AiResult merge(List<AiResult> answers) {
        List<AiResult.SummaryLine> summary = new ArrayList<>();
        String changed = null;
        List<AiResult.Consequence> penalties = new ArrayList<>();
        Set<String> penaltySeen = new HashSet<>();
        List<AiResult.Duty> duties = new ArrayList<>();
        Set<String> dutySeen = new HashSet<>();
        for (int i = 0; i < answers.size(); i++) {
            AiResult r = answers.get(i);
            if (r == null) continue;
            List<AiResult.SummaryLine> lines = Optional.ofNullable(r.summary()).orElse(List.of()).stream()
                    .filter(l -> l != null && l.text() != null && !l.text().isBlank()).toList();
            if (i == 0) summary.addAll(lines);
            else if (!lines.isEmpty()) summary.add(lines.get(0));
            if (changed == null && r.whatChanged() != null && !r.whatChanged().isBlank()) changed = r.whatChanged();
            for (AiResult.Consequence c : Optional.ofNullable(r.penalties()).orElse(List.of())) {
                if (c != null && c.text() != null && penaltySeen.add(c.text().strip().toLowerCase(Locale.ROOT))) penalties.add(c);
            }
            for (AiResult.Duty d : Optional.ofNullable(r.obligations()).orElse(List.of())) {
                if (d == null) continue;
                String key = Objects.toString(d.title(), "").strip().toLowerCase(Locale.ROOT) + "|" + d.paragraphs();
                if (dutySeen.add(key)) duties.add(d);
            }
        }
        return new AiResult(summary.stream().limit(8).toList(), changed == null ? "" : changed, duties, penalties);
    }

    /** The document's opening lines, as {@link AiSimplifyService#prompt} writes them. */
    static String header(Document d) {
        StringBuilder b = new StringBuilder();
        b.append("Type: ").append(d.docType).append('\n');
        b.append("Title: ").append(d.title).append('\n');
        if (d.refNo != null) b.append("Ref no: ").append(d.refNo).append('\n');
        b.append("Dated: ").append(d.issuedOn).append('\n');
        if (d.addressee != null) b.append("Addressed to: ").append(d.addressee).append('\n');
        return b.toString();
    }

    private static String chapterText(Chapter c, ParagraphIndex index) {
        StringBuilder b = new StringBuilder();
        if (c.name != null && !c.name.isBlank()) b.append("## ").append(c.name).append("\n\n");
        for (Paragraph p : c.paragraphs) b.append(paragraphText(c, p, index));
        return b.toString();
    }

    static String paragraphText(Chapter c, Paragraph p, ParagraphIndex index) {
        String label = index.label(new ParagraphIndex.Para(p.no, c.code, c.name, p.body));
        StringBuilder b = new StringBuilder("[Para ").append(label == null ? Objects.toString(p.no, "") : label).append("]");
        if (p.heading != null && !p.heading.isBlank()) b.append(' ').append(p.heading);
        return b.append('\n').append(Objects.toString(p.body, "").strip()).append("\n\n").toString();
    }

    /** A chapter's text in pieces of at most {@code size} characters, cut between paragraphs. */
    static List<String> pieces(Chapter c, ParagraphIndex index, int size) {
        List<String> out = new ArrayList<>();
        String heading = c.name != null && !c.name.isBlank() ? "## " + c.name + "\n\n" : "";
        StringBuilder cur = new StringBuilder(heading);
        for (Paragraph p : c.paragraphs) {
            String t = paragraphText(c, p, index);
            if (cur.length() > heading.length() && cur.length() + t.length() > size) {
                out.add(cur.toString());
                cur = new StringBuilder(heading);
            }
            cur.append(t);
        }
        if (cur.length() > heading.length()) out.add(cur.toString());
        return out;
    }

    /** Text already labelled, cut between paragraphs ("\n\n[Para") into pieces of at most {@code size}. */
    static List<Part> split(String label, String text, int size, boolean preliminary) {
        if (text.length() <= size) return List.of(new Part(label, text, preliminary));
        List<String> pieces = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String block : text.split("(?=\\[Para )|(?=## )")) {
            if (cur.length() > 0 && cur.length() + block.length() > size) { pieces.add(cur.toString()); cur = new StringBuilder(); }
            cur.append(block);
        }
        if (cur.length() > 0) pieces.add(cur.toString());
        List<Part> out = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) out.add(new Part(label + " (part " + (i + 1) + " of " + pieces.size() + ")", pieces.get(i), preliminary));
        return out;
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(28)
    public static final class Description extends PartDescription {
        public Description() {
            super("chapter-reading", "Reading long documents chapter by chapter",
                    "Simplify with AI, for documents with more than one chapter or longer than app.ai.chunk-chars (60,000 characters by default).",
                    List.of(
                            "A document with one chapter that fits in one part is read in one call, as before.",
                            "Otherwise each chapter is its own call. A chapter longer than a part is split between paragraphs, labelled \"(part 2 of 3)\".",
                            "The Preliminary text goes first in every call, word for word: the opening text, the first chapter and any chapter named preliminary, introduction, definitions or interpretation. The same leading text each time lets the provider cache it. The preliminary chapters are also read as their own part, first.",
                            "Each call may give at most 25 duties, so the limit is per chapter, not per document. A call that reaches 25 is marked as hitting its limit, and the trust gate counts such documents.",
                            "The duties of all parts are put together, a duty with the same title and citation once, and then stored in one go, so codes are kept as for any reading.",
                            "The summary is the first part's summary and the first sentence of each later part's, at most 8 sentences. The first part that says what the document changes gives that line. Penalties are put together, each once.",
                            "The run record keeps one row for the document, with the totals, and one row per call, named by its part.",
                            "If any part fails, or the monthly budget stops the run partway (the tokens of the parts already read count), nothing of that document is stored, so duties of the parts not read are never retired."),
                    List.of(
                            "Preliminary chapters longer than half a part are not repeated in each call. Each call then has only the document's opening text before its part.",
                            "A single paragraph longer than a part is sent whole, so that call can be over the part size.",
                            "A duty that the AI states again in two chapters with different words is kept twice; nothing finds such pairs automatically, so an editor merges them in review.",
                            "The summary is built from parts, so it may not read as smoothly as one written from the whole document."));
        }
    }
}
