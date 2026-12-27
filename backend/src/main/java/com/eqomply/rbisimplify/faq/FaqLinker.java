package com.eqomply.rbisimplify.faq;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ties FAQ questions to our documents and paragraphs. Pure: give it the documents once, then ask for each question.
 * <p>
 * <b>rbi_cites</b> ("RBI text"): the question or answer names a document of ours, by a link to its RBI page, by its
 * full title or by its reference number. When the words just before the name give a paragraph ("paragraph 52 of the",
 * "paragraphs 140 and 141 of the", "para 51 of our", "Section 59 of the"), or say "paragraph 57 of the Directions ibid"
 * after it, the link is to that paragraph: the one we hold with that number, else its parent ("65" for "65(1)"), else
 * its first sub-paragraph. A paragraph we don't hold leaves a link to the document as a whole, saying so. A document
 * linked at a paragraph gets no second, document-wide link from the same question.
 * <p>
 * <b>our_mapping</b> ("Our mapping"): a Master Direction whose title is "(Entity – Theme)" or "Master Direction –
 * Theme" is matched when the question has the theme's words (or its acronym, "KYC") and the FAQ is about that entity
 * (its name or acronym, "ARCs", in the FAQ's title, question or answer). At most {@value #MAX_MAPPED} documents per
 * question, else none (too vague to show); never a document the question already cites.
 */
public final class FaqLinker {
    static final int MAX_MAPPED = 3;
    private static final int MIN_TITLE_WORDS = 5;
    private static final int MAX_RANGE = 40;
    private static final int LOOK_BACK = 160;

    /** A document as the linker needs it: paragraph numbers in reading order. */
    public record LinkableDocument(long id, String code, String title, String docType, String sourceUrl, String refNo, List<String> paras) {}

    /** A question with its FAQ page's title. */
    public record LinkableItem(long id, String faqTitle, String question, String answer, List<FaqCitation> citations) {}

    public record FaqLinkRow(long itemId, long documentId, String para, FaqLinkKind kind, String matchedOn) {}

    private static final String NUM = "\\d{1,3}[A-Z]?(?:\\s?\\([0-9a-zA-Z]{1,4}\\))*";
    private static final String LIST = NUM + "(?:\\s*(?:,|and|to|&|-|–)\\s*" + NUM + ")*";
    private static final String REF_WORD = "\\b(para(?:graph)?s?|sections?)\\.?\\s+(" + LIST + ")";
    private static final Pattern PARA_BEFORE = Pattern.compile(REF_WORD + "\\s+of\\s+(?:the|our)\\s*['‘’\"“]?\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern IBID = Pattern.compile(REF_WORD + "\\s+of\\s+the\\s+(?:Master\\s+)?Directions?\\s+ibid\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ONE_NUM = Pattern.compile(NUM);
    private static final Pattern ID = Pattern.compile("[?&]id=(\\d+)", Pattern.CASE_INSENSITIVE);

    private final Map<String, LinkableDocument> bySource = new HashMap<>();
    private final List<Named> titles = new ArrayList<>();
    private final List<RefNo> refNos = new ArrayList<>();
    private final List<Theme> themes = new ArrayList<>();

    private record Named(LinkableDocument doc, String normalized, Pattern pattern) {}
    private record RefNo(LinkableDocument doc, String refNo) {}
    private record Mention(int start, int end, LinkableDocument doc, String named) {}

    public FaqLinker(Collection<LinkableDocument> documents) {
        for (LinkableDocument d : documents) {
            String key = sourceKey(d.sourceUrl());
            if (key != null) bySource.putIfAbsent(key, d);
            List<String> words = words(d.title());
            if (words.size() >= MIN_TITLE_WORDS) titles.add(new Named(d, " " + String.join(" ", words) + " ", titlePattern(words)));
            if (d.refNo() != null) for (String part : d.refNo().split("·")) {
                String p = part.trim();
                if (p.length() >= 10) refNos.add(new RefNo(d, p));
            }
            Theme t = Theme.of(d);
            if (t != null) themes.add(t);
        }
    }

    /** The links of one question, rbi_cites first. */
    public List<FaqLinkRow> links(LinkableItem item) {
        Map<String, FaqLinkRow> out = new LinkedHashMap<>();
        cites(item, FaqCitation.QUESTION, item.question(), out);
        cites(item, FaqCitation.ANSWER, item.answer(), out);
        Set<Long> atParagraph = new HashSet<>();
        for (FaqLinkRow r : out.values()) if (r.para() != null) atParagraph.add(r.documentId());
        out.values().removeIf(r -> r.para() == null && atParagraph.contains(r.documentId()));
        Set<Long> cited = new HashSet<>();
        for (FaqLinkRow r : out.values()) cited.add(r.documentId());
        List<FaqLinkRow> rows = new ArrayList<>(out.values());
        rows.addAll(mapped(item, cited));
        return rows;
    }

    private void cites(LinkableItem item, String field, String text, Map<String, FaqLinkRow> out) {
        if (text == null || text.isEmpty()) return;
        List<Mention> mentions = mentions(item, field, text);
        int previousEnd = 0;
        for (Mention m : mentions) {
            String before = text.substring(Math.max(previousEnd, m.start() - LOOK_BACK), m.start());
            Matcher p = PARA_BEFORE.matcher(before);
            if (p.find()) addParas(item, m.doc(), m.named(), p.group(1), p.group(2), out);
            else add(out, new FaqLinkRow(item.id(), m.doc().id(), null, FaqLinkKind.RBI_CITES, "RBI's FAQ names " + quote(m.named())));
            previousEnd = m.end();
        }
        Matcher ibid = IBID.matcher(text);
        while (ibid.find()) {
            Mention last = null;
            for (Mention m : mentions) if (m.end() <= ibid.start()) last = m;
            if (last != null) addParas(item, last.doc(), last.named(), ibid.group(1), ibid.group(2), out);
        }
    }

    private void addParas(LinkableItem item, LinkableDocument doc, String named, String word, String list, Map<String, FaqLinkRow> out) {
        String says = "RBI's FAQ names " + word.toLowerCase(Locale.ROOT) + " " + list + " of " + quote(named);
        for (String ref : expand(list)) {
            String held = resolve(doc.paras(), ref);
            if (held == null) {
                add(out, new FaqLinkRow(item.id(), doc.id(), null, FaqLinkKind.RBI_CITES, says + "; we don't hold paragraph " + ref + "'s text"));
            } else {
                add(out, new FaqLinkRow(item.id(), doc.id(), held, FaqLinkKind.RBI_CITES,
                        held.equals(ref) ? says : says + "; we hold it as paragraph " + held));
            }
        }
    }

    private static void add(Map<String, FaqLinkRow> out, FaqLinkRow row) {
        out.putIfAbsent(row.documentId() + "|" + Objects.toString(row.para(), "") + "|" + row.kind(), row);
    }

    private List<Mention> mentions(LinkableItem item, String field, String text) {
        List<Mention> found = new ArrayList<>();
        for (FaqCitation c : item.citations()) {
            if (!field.equals(c.field()) || c.start() < 0 || c.end() > text.length() || c.start() >= c.end()) continue;
            LinkableDocument d = bySource.get(sourceKey(c.url()));
            if (d != null) found.add(new Mention(c.start(), c.end(), d, text.substring(c.start(), c.end())));
        }
        String normalized = " " + String.join(" ", words(text)) + " ";
        for (Named n : titles) {
            if (!normalized.contains(n.normalized())) continue;
            Matcher m = n.pattern().matcher(text);
            while (m.find()) addUnlessOverlapping(found, new Mention(m.start(), m.end(), n.doc(), m.group()));
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (RefNo r : refNos) {
            int at = lower.indexOf(r.refNo().toLowerCase(Locale.ROOT));
            if (at >= 0) addUnlessOverlapping(found, new Mention(at, at + r.refNo().length(), r.doc(), r.refNo()));
        }
        found.sort(Comparator.comparingInt(Mention::start));
        return found;
    }

    private static void addUnlessOverlapping(List<Mention> found, Mention m) {
        for (Mention f : found) if (m.start() < f.end() && f.start() < m.end()) return;
        found.add(m);
    }

    private List<FaqLinkRow> mapped(LinkableItem item, Set<Long> cited) {
        String context = String.join(" ", Objects.toString(item.faqTitle(), ""), item.question(), Objects.toString(item.answer(), ""));
        List<Theme> hits = new ArrayList<>();
        for (Theme t : themes) if (!cited.contains(t.doc().id()) && t.matches(item.question(), context)) hits.add(t);
        if (hits.isEmpty() || hits.size() > MAX_MAPPED) return List.of();
        return hits.stream().map(t -> new FaqLinkRow(item.id(), t.doc().id(), null, FaqLinkKind.OUR_MAPPING,
                "Our mapping: the question is about " + quote(t.label()) + (t.entity() == null ? "" : " and the FAQ about " + t.entity()))).toList();
    }

    /** "17 to 23" -> 17..23; "140 and 141" -> both; "65(1)" stays. */
    static List<String> expand(String list) {
        List<String> out = new ArrayList<>();
        Matcher m = ONE_NUM.matcher(list);
        String previous = null;
        int previousEnd = 0;
        while (m.find()) {
            String ref = m.group().replaceAll("\\s+", "");
            String between = list.substring(previousEnd, m.start()).toLowerCase(Locale.ROOT);
            boolean range = previous != null && (between.contains("to") || between.contains("-") || between.contains("–"));
            if (range && previous.matches("\\d+") && ref.matches("\\d+")) {
                int from = Integer.parseInt(previous), to = Integer.parseInt(ref);
                if (to > from && to - from <= MAX_RANGE) for (int i = from + 1; i < to; i++) out.add(String.valueOf(i));
            }
            out.add(ref);
            previous = ref;
            previousEnd = m.end();
        }
        return out.stream().distinct().toList();
    }

    /** Our paragraph for RBI's number: the same, else its parent, else its first sub-paragraph; null when none. */
    static String resolve(List<String> paras, String ref) {
        if (paras == null || paras.isEmpty()) return null;
        String want = ref.replaceAll("\\s+", "");
        for (String parent = want; ; ) {
            for (String p : paras) if (p.replaceAll("\\s+", "").equalsIgnoreCase(parent)) return p;
            int open = parent.lastIndexOf('(');
            if (open <= 0) break;
            parent = parent.substring(0, open);
        }
        for (String p : paras) if (p.replaceAll("\\s+", "").startsWith(want + "(")) return p;
        return null;
    }

    /** "bs_viewmasdirections.aspx:12965" for any spelling of RBI's address of that page; null for other links. */
    static String sourceKey(String url) {
        if (url == null) return null;
        try {
            URI u = URI.create(url.trim().replace(" ", "%20"));
            String host = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
            if (!host.equals("rbi.org.in") && !host.endsWith(".rbi.org.in")) return null;
            String path = u.getPath() == null ? "" : u.getPath();
            String script = path.substring(path.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
            Matcher m = ID.matcher("?" + Objects.toString(u.getRawQuery(), ""));
            return script.isEmpty() || !m.find() ? null : script + ":" + m.group(1);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static List<String> words(String s) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        for (String w : s.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) if (!w.isEmpty()) out.add(w);
        return out;
    }

    private static Pattern titlePattern(List<String> words) {
        StringBuilder sb = new StringBuilder("(?<![\\p{L}\\p{N}])");
        for (int i = 0; i < words.size(); i++) {
            if (i > 0) sb.append("[^\\p{L}\\p{N}]+");
            sb.append(Pattern.quote(words.get(i)));
        }
        return Pattern.compile(sb.append("(?![\\p{L}\\p{N}])").toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    private static String quote(String s) {
        String t = s.length() > 240 ? s.substring(0, 237) + "..." : s;
        return "\"" + t + "\"";
    }

    /** A Master Direction's theme ("Know Your Customer", KYC) and entity ("Asset Reconstruction Companies", ARC). */
    record Theme(LinkableDocument doc, String label, String phrase, Pattern acronym, String entity, Pattern entityName, Pattern entityAcronym) {
        private static final Pattern NEW_STYLE = Pattern.compile(
                "^Reserve Bank of India\\s*[(\\[](.+?)\\s[–-]\\s(.+?)[)\\]]\\s*(?:Amendment\\s+)?Directions?\\b");
        private static final Pattern OLD_STYLE = Pattern.compile("^Master Directions?\\s*(?:[–-]|\\bon\\b)\\s*(.+)$", Pattern.CASE_INSENSITIVE);
        private static final Pattern TAIL = Pattern.compile("(?i)(?:\\s*\\bdated\\b.*|[\\s,]*\\b(?:Master\\s+)?Directions?\\b[\\s,]*(?:\\d{4})?\\s*|,\\s*\\d{4}\\s*)$");
        private static final Pattern PAREN_ACRONYM = Pattern.compile("\\(([A-Z][A-Za-z]{1,9})\\)");
        private static final Set<String> SMALL = Set.of("of", "and", "the", "for", "in", "on", "to", "&");

        static Theme of(LinkableDocument d) {
            if (d.docType() == null || !d.docType().equalsIgnoreCase("Master Direction") || d.title() == null) return null;
            String entity = null, theme;
            Matcher n = NEW_STYLE.matcher(d.title());
            Matcher o = OLD_STYLE.matcher(d.title());
            if (n.find()) { entity = n.group(1).trim(); theme = n.group(2).trim(); }
            else if (o.find()) theme = TAIL.matcher(o.group(1).trim()).replaceAll("").trim();
            else return null;
            Matcher a = PAREN_ACRONYM.matcher(theme);
            Pattern acronym = null;
            while (a.find()) {
                String acr = a.group(1).replaceAll("s$", "");
                if (acr.chars().filter(Character::isUpperCase).count() >= 2) acronym = Pattern.compile("\\b" + Pattern.quote(acr) + "s?\\b");
            }
            if (acronym == null) acronym = initials(PAREN_ACRONYM.matcher(theme).replaceAll(" "), 3);
            List<String> phraseWords = words(PAREN_ACRONYM.matcher(theme).replaceAll(" "));
            String phrase = phraseWords.size() >= 2 ? " " + String.join(" ", phraseWords) + " " : null;
            if (phrase == null && acronym == null) return null;
            return new Theme(d, theme, phrase, acronym, entity, entity == null ? null : entityName(entity), entity == null ? null : initials(entity, 2));
        }

        boolean matches(String question, String context) {
            String q = " " + String.join(" ", words(question)) + " ";
            boolean theme = (phrase != null && q.contains(phrase)) || (acronym != null && acronym.matcher(question).find());
            if (!theme) return false;
            if (entity == null) return true;
            String normalized = " " + String.join(" ", words(context)) + " ";
            return entityName.matcher(normalized).find() || (entityAcronym != null && entityAcronym.matcher(context).find());
        }

        /** "asset reconstruction companies" -> "asset reconstruction compan(y|ies)", on lower-case words. */
        private static Pattern entityName(String entity) {
            List<String> w = words(entity);
            if (w.isEmpty()) return Pattern.compile("(?!)");
            String last = w.get(w.size() - 1);
            String tail = last.endsWith("ies") ? Pattern.quote(last.substring(0, last.length() - 3)) + "(?:y|ies)"
                    : last.endsWith("s") ? Pattern.quote(last.substring(0, last.length() - 1)) + "s?" : Pattern.quote(last) + "s?";
            StringBuilder sb = new StringBuilder(" ");
            for (int i = 0; i < w.size() - 1; i++) sb.append(Pattern.quote(w.get(i))).append(' ');
            return Pattern.compile(sb.append(tail).append(' ').toString());
        }

        /**
         * "Non-Banking Financial Companies" -> NBFC(s); "Urban Co-operative Banks" -> UCB(s); "Know Your Customer" -> KYC;
         * null when a word isn't capitalised or there are fewer than {@code min} letters.
         */
        private static Pattern initials(String entity, int min) {
            StringBuilder sb = new StringBuilder();
            for (String word : entity.replaceAll("[,;:()]", " ").trim().split("\\s+")) {
                if (word.isEmpty() || SMALL.contains(word.toLowerCase(Locale.ROOT))) continue;
                String[] parts = word.split("-");
                for (int i = 0; i < parts.length; i++) {
                    if (parts[i].isEmpty()) continue;
                    char c = parts[i].charAt(0);
                    if (i == 0 && !Character.isUpperCase(c)) return null;
                    if (i == 0 || Character.isUpperCase(c)) sb.append(c);
                }
            }
            return sb.length() < min ? null : Pattern.compile("\\b" + Pattern.quote(sb.toString()) + "s?\\b");
        }
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(57)
    public static final class Description extends PartDescription {
        public Description() {
            super("faq-linker", "FAQ links to our documents",
                    "FAQ links, rebuilt at start-up and after each RBI import, shown beside documents and paragraphs.",
                    List.of(
                            "\"RBI text\" link: the question or answer names one of our documents, by a link to its RBI page, its full title or its reference number.",
                            "When the words just before the name give a paragraph (\"paragraph 52 of the\", \"paras 140 and 141 of the\"), or \"paragraph 57 of the Directions ibid\" follows it, the link is to that paragraph: ours with that number, else its parent (\"65\" for \"65(1)\"), else its first sub-paragraph.",
                            "\"Our mapping\" link: a Master Direction whose title names an entity and a theme is matched when the question has the theme's words (or its short form, such as KYC) and the FAQ is about that entity."),
                    List.of(
                            "\"Our mapping\" links match words in titles, not meaning, and readers see them as our mapping, not RBI's.",
                            "A question that matches more than 3 documents by title words gets no \"our mapping\" link, because that is too vague to show.",
                            "A paragraph number we don't hold leaves a link to the document as a whole, which says so."));
        }
    }
}
