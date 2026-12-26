package com.eqomply.rbisimplify.impact;

import com.eqomply.rbisimplify.document.*;
import com.eqomply.rbisimplify.document.DocumentStatusService.Statuses;
import com.eqomply.rbisimplify.document.Dtos.ParagraphNotice;
import com.eqomply.rbisimplify.impact.AmendmentReader.Target;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;

/**
 * The change notices on a document's stored paragraphs: which documents change, insert, delete or repeal each one.
 * A comparison row stored on the document gives the kind, tied to its changer as the impact note ties rows; a changer
 * whose own words cite the paragraph ("paragraph 12") gives "Changed" (or "Repealed"). One notice per changer and
 * paragraph, soonest first. A row that inserts or deletes only part of a stored paragraph gives that paragraph "Changed".
 */
@Component
public class ParagraphNotices {
    private static final Comparator<ParagraphNotice> SOONEST_FIRST =
            Comparator.comparing(ParagraphNotice::effectiveOn, Comparator.nullsLast(Comparator.<LocalDate>naturalOrder()))
                    .thenComparing(ParagraphNotice::documentCode);

    private final AmendmentReader amendments;
    private final ComparisonRepository comparisons;

    public ParagraphNotices(AmendmentReader amendments, ComparisonRepository comparisons) {
        this.amendments = amendments; this.comparisons = comparisons;
    }

    /** Notices by paragraph id; paragraphs with none are left out. */
    public Map<Long, List<ParagraphNotice>> of(Document d, Statuses status) {
        List<Target> changers = amendments.changers(d);
        if (changers.isEmpty()) return Map.of();
        Map<String, Target> byCode = new LinkedHashMap<>();
        Map<String, String> words = new LinkedHashMap<>();
        for (Target t : changers) {
            byCode.put(t.document().code, t);
            words.put(t.document().code, AmendmentReader.wordsOf(t.document()));
        }
        List<ComparisonRow> rows = comparisons.findByDocument(d).map(c -> c.rows).orElse(List.of());
        Map<Long, List<ParagraphNotice>> out = new HashMap<>();
        for (Chapter c : d.chapters)
            for (Paragraph p : c.paragraphs) {
                Map<String, NoticeKind> found = kindsByChanger(p.no, rows, byCode, words);
                if (found.isEmpty()) continue;
                List<ParagraphNotice> notices = new ArrayList<>();
                found.forEach((code, kind) -> notices.add(notice(byCode.get(code).document(), kind, status)));
                notices.sort(SOONEST_FIRST);
                out.put(p.id, notices);
            }
        return out;
    }

    /** Rows first, since they say how the paragraph changed; then changers that only cite it. */
    static Map<String, NoticeKind> kindsByChanger(String paragraphNo, List<ComparisonRow> rows, Map<String, Target> changers,
                                                  Map<String, String> words) {
        Map<String, NoticeKind> found = new LinkedHashMap<>();
        for (ComparisonRow r : rows) {
            NoticeKind kind = NoticeKind.ofRow(r.kind);
            if (kind == null || !ParaMentions.covers(r.para, paragraphNo)) continue;
            // Inserting or deleting a sub-paragraph ("41(3)") changes paragraph 41; it neither starts nor ends it.
            if (kind != NoticeKind.CHANGED && !ParaMentions.coversWhole(r.para, paragraphNo)) kind = NoticeKind.CHANGED;
            for (String owner : AmendmentReader.owners(r.para, words)) found.putIfAbsent(owner, kind);
        }
        words.forEach((code, text) -> {
            if (!found.containsKey(code) && ParaMentions.citedIn(text, paragraphNo))
                found.put(code, NoticeKind.ofRelation(changers.get(code).relation()));
        });
        return found;
    }

    private static ParagraphNotice notice(Document changer, NoticeKind kind, Statuses status) {
        return new ParagraphNotice(changer.code, DtoMapper.shortTitle(changer), changer.effectiveOn,
                status.of(changer).kind().name(), kind.label(), InForceOn.on(changer.effectiveOn, status.today()));
    }
}
