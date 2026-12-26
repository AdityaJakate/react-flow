package com.eqomply.rbisimplify.impact;

import com.eqomply.rbisimplify.document.*;
import com.eqomply.rbisimplify.document.Dtos.SourceTagView;
import com.eqomply.rbisimplify.impact.ImpactNote.ComparedText;
import com.eqomply.rbisimplify.impact.ImpactNote.TextChangeRow;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.SourceTag;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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

    /** A document this one amends, and how. */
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
                List<TextChangeRow> rows = rowsOf(d, c, ownText, otherChangersText(d, t.document()));
                if (!rows.isEmpty()) out.add(view(c, rows));
            });
        }
        return out;
    }

    private static List<TextChangeRow> rowsOf(Document d, Comparison c, String ownText, List<String> othersText) {
        if (othersText.isEmpty()) return c.rows.stream().map(r -> row(r, true)).toList();
        List<TextChangeRow> rows = new ArrayList<>();
        for (ComparisonRow r : c.rows) {
            if (ParaMentions.mentionedIn(r.para, ownText)) rows.add(row(r, true));
            else if (othersText.stream().noneMatch(t -> ParaMentions.mentionedIn(r.para, t))) rows.add(row(r, false));
        }
        return rows;
    }

    /** The words of every other published document that changes the target. */
    private List<String> otherChangersText(Document self, Document target) {
        Stream<Document> in = links.findByTo(target).stream().filter(l -> CHANGES.equals(l.relation)).map(l -> l.from);
        Stream<Document> out = links.findByFromOrderBySortOrder(target).stream().filter(l -> "Changed by".equals(l.relation)).map(l -> l.to);
        return Stream.concat(in, out).filter(o -> o.published && !o.code.equals(self.code))
                .collect(Collectors.toMap(o -> o.code, o -> o, (a, b) -> a, LinkedHashMap::new)).values().stream()
                .map(AmendmentReader::wordsOf).toList();
    }

    /** A document's words, without its obligations: enough to see which paragraphs it names. */
    static String wordsOf(Document d) {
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
