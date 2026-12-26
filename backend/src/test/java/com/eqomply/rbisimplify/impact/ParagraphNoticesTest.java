package com.eqomply.rbisimplify.impact;

import com.eqomply.rbisimplify.document.ComparisonRow;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.impact.AmendmentReader.Target;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The rbc comparison and its changers, as in the seed pack. */
class ParagraphNoticesTest {
    static final List<ComparisonRow> RBC_ROWS = List.of(row("6", "Added"), row("101A to 101ZA", "Added"),
            row("100A to 100AB", "Added"), row("26, 27, 89 to 100", "Removed"), row("22", "Same"));

    final Map<String, Target> changers = new LinkedHashMap<>();
    final Map<String, String> words = new LinkedHashMap<>();

    void changer(String code, String relation, String text) {
        Document d = new Document();
        d.code = code;
        changers.put(code, new Target(d, relation));
        words.put(code, text);
    }

    @Test
    void rowsGiveTheKindToTheChangerThatNamesThem() {
        changer("rbcA2", "Changes", "Inserts paragraphs 101A to 101ZA on advertising.");
        changer("rbcA3", "Changes", "Removes paragraphs 26, 27 and 89 to 100 and adds paragraphs 100A to 100AB.");
        assertThat(ParagraphNotices.kindsByChanger("101A", RBC_ROWS, changers, words)).containsExactly(Map.entry("rbcA2", NoticeKind.INSERTED));
        assertThat(ParagraphNotices.kindsByChanger("100D", RBC_ROWS, changers, words)).containsExactly(Map.entry("rbcA3", NoticeKind.INSERTED));
        assertThat(ParagraphNotices.kindsByChanger("95", RBC_ROWS, changers, words)).containsExactly(Map.entry("rbcA3", NoticeKind.DELETED));
        assertThat(ParagraphNotices.kindsByChanger("6", RBC_ROWS, changers, words)).as("no changer names row 6").isEmpty();
        assertThat(ParagraphNotices.kindsByChanger("22", RBC_ROWS, changers, words)).as("a Same row changes nothing").isEmpty();
        assertThat(ParagraphNotices.kindsByChanger("3", RBC_ROWS, changers, words)).isEmpty();
    }

    @Test
    void theOnlyChangerOwnsEveryRow() {
        changer("secA", "Changes", "Amends the securitisation directions.");
        List<ComparisonRow> rows = List.of(row("26", "Rewritten"), row("27A", "Added"));
        assertThat(ParagraphNotices.kindsByChanger("26", rows, changers, words)).containsExactly(Map.entry("secA", NoticeKind.CHANGED));
        assertThat(ParagraphNotices.kindsByChanger("27", rows, changers, words)).isEmpty();
    }

    @Test
    void aChangerThatOnlyCitesTheParagraphChangesOrRepealsIt() {
        changer("nt-13539", "Changes", "Paragraphs 12, 24 and 31 are replaced, paragraph 15(4) is deleted.");
        changer("nt-13396", "Repeals", "Repeals paragraph 69 with the whole Direction.");
        assertThat(ParagraphNotices.kindsByChanger("24", List.of(), changers, words)).containsExactly(Map.entry("nt-13539", NoticeKind.CHANGED));
        assertThat(ParagraphNotices.kindsByChanger("69", List.of(), changers, words)).containsExactly(Map.entry("nt-13396", NoticeKind.REPEALED));
        assertThat(ParagraphNotices.kindsByChanger("11(2)", List.of(), changers, words)).isEmpty();
    }

    private static ComparisonRow row(String para, String kind) {
        ComparisonRow r = new ComparisonRow();
        r.para = para; r.kind = kind;
        return r;
    }
}
