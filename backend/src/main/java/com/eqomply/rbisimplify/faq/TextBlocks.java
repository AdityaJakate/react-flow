package com.eqomply.rbisimplify.faq;

import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * A page's text as the blocks a reader sees, in order: paragraphs, list items, headings and rules, each with its
 * links. Whitespace runs become one space; the words are otherwise unchanged. A table row whose cells hold only text
 * is one block, its cells joined by " | "; a table used for layout (cells holding paragraphs) is read through.
 */
final class TextBlocks {
    private TextBlocks() {}

    enum Kind { PARAGRAPH, LIST_ITEM, HEADING, RULE }

    /** A link inside a block's text, from {@code start} to {@code end}; {@code url} is absolute. */
    record Link(int start, int end, String url) {}

    /**
     * {@code style} names how the page set the block apart: its tag and class, and "+b" when all its text is bold
     * ("p.head", "p.+b"); "row" for a table row and "text" for loose text in a container.
     */
    record Block(Kind kind, String text, List<Link> links, String style) {}

    private static final Set<String> BLOCK = Set.of("p", "div", "table", "tbody", "thead", "tfoot", "tr", "td", "th", "ul", "ol",
            "li", "h1", "h2", "h3", "h4", "h5", "h6", "section", "article", "header", "footer", "main", "nav", "aside", "form",
            "blockquote", "pre", "dl", "dt", "dd", "hr", "center", "fieldset", "figure", "figcaption", "caption", "body", "html");
    private static final Set<String> LEAF = Set.of("p", "h1", "h2", "h3", "h4", "h5", "h6", "dt", "dd", "caption", "figcaption", "pre");
    private static final Set<String> SKIP = Set.of("script", "style", "noscript", "img", "svg", "button", "input", "select",
            "textarea", "iframe", "head", "map", "object");

    static List<Block> of(Element root) {
        List<Block> out = new ArrayList<>();
        walk(root, out);
        return out;
    }

    private static void walk(Element e, List<Block> out) {
        String tag = e.normalName();
        if (SKIP.contains(tag)) return;
        if (tag.equals("hr")) { out.add(new Block(Kind.RULE, "", List.of(), "hr")); return; }
        boolean leaf = !hasBlockChild(e);
        if (leaf && LEAF.contains(tag)) { emit(tag.matches("h[1-6]") ? Kind.HEADING : Kind.PARAGRAPH, e, out); return; }
        if (tag.equals("li") && !hasAny(e, "ul", "ol", "table")) { emit(Kind.LIST_ITEM, e, out); return; }
        if (tag.equals("tr") && textOnlyCells(e)) { row(e, out); return; }
        // A container: runs of inline content between its block children are paragraphs of their own.
        Inline run = new Inline();
        for (Node n : e.childNodes()) {
            if (n instanceof Element c && (BLOCK.contains(c.normalName()) || hasBlockChild(c))) {
                run.flush(Kind.PARAGRAPH, "text", out);
                run = new Inline();
                walk(c, out);
            } else {
                run.add(n);
            }
        }
        run.flush(Kind.PARAGRAPH, "text", out);
    }

    private static void emit(Kind kind, Element e, List<Block> out) {
        Inline in = new Inline();
        for (Node n : e.childNodes()) in.add(n);
        in.flush(kind, style(e), out);
    }

    private static String style(Element e) {
        String bold = String.join("", e.select("b, strong").eachText()).replaceAll("\\s+", "");
        boolean allBold = !bold.isEmpty() && bold.equals(e.text().replaceAll("\\s+", ""));
        return e.normalName() + "." + e.className().trim().toLowerCase() + (allBold ? "+b" : "");
    }

    private static void row(Element tr, List<Block> out) {
        Inline in = new Inline();
        for (Element cell : tr.children()) {
            if (!cell.normalName().equals("td") && !cell.normalName().equals("th")) continue;
            Inline c = new Inline();
            for (Node n : cell.childNodes()) c.add(n);
            if (c.isEmpty()) continue;
            if (!in.isEmpty()) in.text(" | ");
            in.append(c);
        }
        in.flush(Kind.PARAGRAPH, "row", out);
    }

    private static boolean textOnlyCells(Element tr) {
        for (Element cell : tr.children()) if (hasBlockChild(cell)) return false;
        return true;
    }

    private static boolean hasBlockChild(Element e) {
        for (Element c : e.children()) {
            String t = c.normalName();
            if (BLOCK.contains(t) || hasBlockChild(c)) return true;
        }
        return false;
    }

    private static boolean hasAny(Element e, String... tags) {
        for (String t : tags) if (!e.getElementsByTag(t).isEmpty()) return true;
        return false;
    }

    /** Inline text being collected, with collapsed spaces and its links. */
    private static final class Inline {
        private final StringBuilder sb = new StringBuilder();
        private final List<Link> links = new ArrayList<>();
        private boolean pendingSpace;

        boolean isEmpty() { return sb.isEmpty(); }

        void add(Node n) {
            if (n instanceof TextNode t) { text(t.getWholeText()); return; }
            if (!(n instanceof Element e) || SKIP.contains(e.normalName())) return;
            if (e.normalName().equals("br")) { pendingSpace = !sb.isEmpty(); return; }
            String url = e.normalName().equals("a") ? linkUrl(e) : null;
            int start = sb.length();
            for (Node c : e.childNodes()) add(c);
            while (start < sb.length() && sb.charAt(start) == ' ') start++;
            if (url != null && sb.length() > start) links.add(new Link(start, sb.length(), url));
        }

        void text(String raw) {
            for (int i = 0; i < raw.length(); i++) {
                char ch = raw.charAt(i);
                if (Character.isWhitespace(ch) || ch == '\u00a0') { pendingSpace = !sb.isEmpty(); continue; }
                if (pendingSpace) { sb.append(' '); pendingSpace = false; }
                sb.append(ch);
            }
        }

        void append(Inline other) {
            if (pendingSpace && !other.isEmpty()) { sb.append(' '); pendingSpace = false; }
            int offset = sb.length();
            sb.append(other.sb);
            for (Link l : other.links) links.add(new Link(l.start() + offset, l.end() + offset, l.url()));
        }

        void flush(Kind kind, String style, List<Block> out) {
            if (sb.isEmpty()) return;
            out.add(new Block(kind, sb.toString(), List.copyOf(links), style));
        }

        private static String linkUrl(Element a) {
            String href = a.attr("href").trim();
            if (href.isEmpty() || href.startsWith("#") || href.toLowerCase().startsWith("javascript:")) return null;
            String abs = a.absUrl("href");
            return abs.isEmpty() ? href : abs;
        }
    }
}
