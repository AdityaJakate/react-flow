package com.eqomply.rbisimplify.penalty;

import com.eqomply.rbisimplify.penalty.PenaltyDtos.*;

import java.util.*;

/**
 * The penalties page for one filter: rows of the chosen entity group and theme, the sample size in words, the group's
 * verified statutory sections, and every group and theme with its count over all loaded penalties. Pure.
 */
public final class PenaltyListing {
    private PenaltyListing() {}

    /** Below this many penalties a page says the sample is too small to read a trend from. */
    public static final int TREND_SAMPLE = 20;
    public static final String MAPPING_NOTE = "Entity type and theme are our mapping from the entity's name and the linked "
            + "document. RBI's press release is the source.";
    static final String DOCUMENT = "document";
    static final String DUTY_TYPE = "duty_type";

    /** A loaded penalty row with its group; rows arrive newest first and keep that order. */
    public record Entry(Row row, EntityGroup group) {}

    public static Result of(List<Entry> all, Map<EntityGroup, List<Power>> powers, EntityGroup group, String theme) {
        List<Row> rows = all.stream()
                .filter(e -> group == null || e.group() == group)
                .filter(e -> theme == null || e.row().themes().stream().anyMatch(t -> t.key().equals(theme)))
                .map(Entry::row).toList();
        return new Result(group == null ? null : group.name(), theme, all.size(), rows.size(), sampleNote(rows.size(), group),
                rows.size() < TREND_SAMPLE, group == null ? List.of() : powers.getOrDefault(group, List.of()),
                groups(all, powers), themes(all), rows, MAPPING_NOTE);
    }

    /** "8 penalties loaded for NBFCs; too few to read a trend", "1 penalty loaded", "25 penalties loaded for banks". */
    public static String sampleNote(int count, EntityGroup group) {
        String s = count + (count == 1 ? " penalty" : " penalties") + " loaded" + (group == null ? "" : " for " + group.inSentence());
        return count < TREND_SAMPLE ? s + "; too few to read a trend" : s;
    }

    private static List<Group> groups(List<Entry> all, Map<EntityGroup, List<Power>> powers) {
        Map<EntityGroup, Integer> counts = new EnumMap<>(EntityGroup.class);
        all.forEach(e -> counts.merge(e.group(), 1, Integer::sum));
        return Arrays.stream(EntityGroup.values()).map(g -> new Group(g.name(), g.label(), g.entityTypes(),
                counts.getOrDefault(g, 0), powers.getOrDefault(g, List.of()))).toList();
    }

    private static List<Theme> themes(List<Entry> all) {
        Map<String, ThemeRef> refs = new LinkedHashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        for (Entry e : all)
            for (ThemeRef t : e.row().themes()) {
                refs.putIfAbsent(t.key(), t);
                counts.merge(t.key(), 1, Integer::sum);
            }
        return refs.values().stream()
                .map(t -> new Theme(t.key(), t.label(), t.key().startsWith(PenaltyThemes.DOCUMENT_PREFIX) ? DOCUMENT : DUTY_TYPE,
                        counts.get(t.key())))
                .sorted(Comparator.comparing(Theme::count).reversed().thenComparing(Theme::kind).thenComparing(Theme::label))
                .toList();
    }
}
