package com.eqomply.rbisimplify.impact;

import com.eqomply.rbisimplify.document.*;
import com.eqomply.rbisimplify.document.Dtos.SourceTagView;
import com.eqomply.rbisimplify.impact.ImpactNote.ComparedText;
import com.eqomply.rbisimplify.impact.ImpactNote.TextChangeRow;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.SourceTag;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * What a document amends and the stored text comparisons that show it. Comparisons are kept on the amended document
 * and may cover several amendments; a row is this document's when it is the only one changing that text, or when its
 * own words name the row's paragraphs. A row that no amending document names is kept, marked not attributed.
 */
@Component
public class AmendmentReader {
    static final String CHANGES = "Changes";
    static final String REPEALS = "Repeals";
    static final String UPDATES = "Updates";
    /** Comparison rows are written by editors: they paraphrase the text, so they are not tagged as RBI's words. */
    static final SourceTagView EDITOR_TAG = new SourceTagView(SourceTag.Kind.REVIEWED.name(), null, null);

    /** A document this one amends (or that amends this one), and how, from the changer's side. */
    public record Target(Document document, String relation) {}

    private final DocumentLinkRepository links;
    private final ComparisonRepository comparisons;

    public AmendmentReader(DocumentLinkRepository links, ComparisonRepository comparisons) {
        this.links = links; this.comparisons = comparisons;
    }

    /** Outgoing Changes and Repeals, and the incoming links that say the same from the other side, each document once. */
    public List<Target> targets(Document d) {
        Map<String, Target> out = new LinkedHashMap<>();
        for (DocumentLink l : links.findByFromOrderBySortOrder(d))
            if (CHANGES.equals(l.relation) || REPEALS.equals(l.relation)) add(out, l.to, l.relation);
        for (DocumentLink l : links.findByTo(d)) {
            String relation = switch (l.relation) {
                case "Changed by" -> CHANGES;
                case "Repealed by" -> REPEALS;
                case "Updated by" -> UPDATES;
                default -> null;
            };
            if (relation != null) add(out, l.from, relation);
        }
        return List.copyOf(out.values());
    }

    private static void add(Map<String, Target> out, Document other, String relation) {
        if (other.published) out.putIfAbsent(other.code, new Target(other, relation));
    }

    /**
     * The document's own comparison, then the comparison of each document it changes, keeping the rows that are its own.
     * @param ownText the document's own words (title, summary, paragraphs, obligations), searched for paragraph numbers
     */
    public List<ComparedText> compare(Document d, List<Target> targets, String ownText) {
        List<ComparedText> out = new ArrayList<>();
        comparisons.findByDocument(d).ifPresent(c -> out.add(view(c, c.rows.stream().map(r -> row(r, true)).toList())));
        for (Target t : targets) {
            if (!CHANGES.equals(t.relation())) continue;
            comparisons.findByDocument(t.document()).ifPresent(c -> {
                Map<String, String> words = new LinkedHashMap<>();
                words.put(d.code, ownText);
                changers(t.document()).stream()
                        .filter(x -> CHANGES.equals(x.relation()) && !x.document().code.equals(d.code))
                        .forEach(x -> words.put(x.document().code, wordsOf(x.document())));
                List<TextChangeRow> rows = rowsOf(d, c, words);
                if (!rows.isEmpty()) out.add(view(c, rows));
            });
        }
        return out;
    }

    /** The rows this document owns, and the rows no changer can be tied to (kept, not attributed). */
    private static List<TextChangeRow> rowsOf(Document d, Comparison c, Map<String, String> wordsByChanger) {
        List<TextChangeRow> rows = new ArrayList<>();
        for (ComparisonRow r : c.rows) {
            List<String> owners = owners(r.para, wordsByChanger);
            if (owners.contains(d.code)) rows.add(row(r, true));
            else if (owners.isEmpty()) rows.add(row(r, false));
        }
        return rows;
    }

    /**
     * The changers a comparison row belongs to: the only changer, else every changer whose words name the row's
     * paragraphs. Empty when several change the document and none names it.
     */
    public static <K> List<K> owners(String rowPara, Map<K, String> wordsByChanger) {
        if (wordsByChanger.size() == 1) return List.copyOf(wordsByChanger.keySet());
        List<K> out = new ArrayList<>();
        wordsByChanger.forEach((k, words) -> { if (ParaMentions.mentionedIn(rowPara, words)) out.add(k); });
        return out;
    }

    /**
     * The published documents that change or repeal this one, from either side of the link, each once, with the
     * relation from the changer's side (Changes or Repeals).
     */
    public List<Target> changers(Document target) {
        Map<String, Target> out = new LinkedHashMap<>();
        for (DocumentLink l : links.findByTo(target))
            if (CHANGES.equals(l.relation) || REPEALS.equals(l.relation)) add(out, l.from, l.relation);
        for (DocumentLink l : links.findByFromOrderBySortOrder(target)) {
            if ("Changed by".equals(l.relation)) add(out, l.to, CHANGES);
            else if ("Repealed by".equals(l.relation)) add(out, l.to, REPEALS);
        }
        return List.copyOf(out.values());
    }

    /** A document's words, without its obligations: enough to see which paragraphs it names. */
    public static String wordsOf(Document d) {
        StringBuilder sb = new StringBuilder();
        append(sb, d.title);
        if (d.summary != null) d.summary.forEach(s -> append(sb, s));
        append(sb, d.aiChanges);
        for (Chapter c : d.chapters) for (Paragraph p : c.paragraphs) { append(sb, p.no); append(sb, p.heading); append(sb, p.body); }
        return sb.toString();
    }

    /** {@link #wordsOf} plus the paragraphs its obligations cite. */
    static String wordsOf(Document d, List<Obligation> obligations) {
        StringBuilder sb = new StringBuilder(wordsOf(d));
        for (Obligation o : obligations) { append(sb, o.para); append(sb, o.title); }
        return sb.toString();
    }

    private static void append(StringBuilder sb, String s) {
        if (s != null && !s.isBlank()) sb.append(s).append('\n');
    }

    private static ComparedText view(Comparison c, List<TextChangeRow> rows) {
        return new ComparedText(DtoMapper.ref(c.document), c.oldLabel, c.newLabel, c.line, EDITOR_TAG, rows);
    }

    private static TextChangeRow row(ComparisonRow r, boolean attributed) {
        return new TextChangeRow(r.para, r.kind, r.oldText, r.newText, r.note, attributed);
    }
}
