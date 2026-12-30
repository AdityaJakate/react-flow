package com.eqomply.rbisimplify.document;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A paragraph's stable key inside its document, as paragraph_version stores it: "c2/5.1" (chapter code, then the
 * paragraph number), with "#2", "#3" when one chapter stores the same number twice, and "#p7" for a paragraph with no
 * number (7 is its place in the chapter). The same rule as V67's backfill, so the two always agree. Pure.
 */
public final class VersionAddress {
    private VersionAddress() {}

    public static final int MAX = 120;

    /** One paragraph of a chapter, in the chapter's order. */
    public record Slot(String no, int sortOrder) {}

    /** The address of the paragraph numbered {@code no}, the {@code nth} of that number in its chapter (1 for the first). */
    public static String of(String chapterCode, String no, int sortOrder, int nth) {
        String n = number(no, sortOrder);
        String a = (chapterCode == null ? "" : chapterCode) + "/" + n + (nth > 1 ? "#" + nth : "");
        return a.length() <= MAX ? a : a.substring(0, MAX);
    }

    /** The addresses of a chapter's paragraphs, given in the chapter's order (by sort order, then id). */
    public static List<String> ofChapter(String chapterCode, List<Slot> slots) {
        Map<String, Integer> seen = new HashMap<>();
        return slots.stream().map(s -> {
            int nth = seen.merge(number(s.no(), s.sortOrder()).toLowerCase(Locale.ROOT), 1, Integer::sum);
            return of(chapterCode, s.no(), s.sortOrder(), nth);
        }).toList();
    }

    private static String number(String no, int sortOrder) {
        return no == null || no.strip().isEmpty() ? "#p" + sortOrder : no.strip();
    }
}
