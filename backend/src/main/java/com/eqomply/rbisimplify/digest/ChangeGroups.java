package com.eqomply.rbisimplify.digest;

import com.eqomply.rbisimplify.digest.Digest.DocumentChanges;
import com.eqomply.rbisimplify.document.Dtos.SiteChangeView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Register changes grouped by the document that caused them, newest document first, counted by kind. Pure. */
public final class ChangeGroups {
    private ChangeGroups() {}

    public static List<DocumentChanges> group(List<SiteChangeView> changes, Function<String, String> urlFor) {
        Map<String, int[]> counts = new LinkedHashMap<>();
        Map<String, String> titles = new LinkedHashMap<>();
        for (SiteChangeView c : changes) {
            int[] n = counts.computeIfAbsent(c.documentCode(), k -> new int[3]);
            titles.putIfAbsent(c.documentCode(), c.documentTitle());
            switch (c.kind()) {
                case "added" -> n[0]++;
                case "changed" -> n[1]++;
                case "retired" -> n[2]++;
                default -> { }
            }
        }
        List<DocumentChanges> out = new ArrayList<>();
        counts.forEach((code, n) -> {
            if (n[0] + n[1] + n[2] > 0) out.add(new DocumentChanges(code, titles.get(code), urlFor.apply(code), n[0], n[1], n[2]));
        });
        return out;
    }
}
