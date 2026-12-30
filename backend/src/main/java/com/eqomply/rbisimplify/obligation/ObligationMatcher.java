package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Pairs the obligations a document had with the duties a new AI reading of it found, so a duty keeps its code
 * across readings. Same title (ignoring case, spacing and punctuation) is a match; otherwise the same cited
 * paragraphs and title words that overlap by Jaccard: at least half of the words in the two titles together are shared.
 * Best scores are paired first and each side is used once.
 * Pure.
 */
public final class ObligationMatcher {
    private ObligationMatcher() {}

    static final double MIN_WORD_OVERLAP = 0.5;

    /** What two obligations are compared on. */
    public record Key(String title, Set<String> paras) {
        public static Key of(String title, String paraCitation) {
            Set<String> paras = paraCitation == null ? Set.of() : Arrays.stream(paraCitation.split(","))
                    .map(ParagraphIndex::key).filter(s -> !s.isEmpty()).collect(Collectors.toUnmodifiableSet());
            return new Key(title, paras);
        }
    }

    /** One result: both sides matched, an existing one with no new duty (retired), or a new duty (added). */
    public record Match<E, N>(E existing, N incoming) {
        public boolean matched() { return existing != null && incoming != null; }
    }

    public static <E, N> List<Match<E, N>> match(List<E> existing, Function<E, Key> existingKey,
                                                 List<N> incoming, Function<N, Key> incomingKey) {
        List<Key> ek = existing.stream().map(existingKey).toList();
        List<Key> nk = incoming.stream().map(incomingKey).toList();
        return match(existing, incoming, (i, j) -> score(ek.get(i), nk.get(j)));
    }

    /** A score of the {@code i}th existing against the {@code j}th incoming: 0 for no match, higher for a closer one. */
    @FunctionalInterface
    public interface Scorer { double score(int i, int j); }

    /**
     * The same pairing with another way of scoring: best scores first, each side used once. Used to find where a
     * retired duty went among another document's duties ({@code SuccessorRules}), where paragraph numbers differ.
     */
    public static <E, N> List<Match<E, N>> match(List<E> existing, List<N> incoming, Scorer scorer) {
        List<int[]> pairs = new ArrayList<>();
        List<Double> scores = new ArrayList<>();
        for (int i = 0; i < existing.size(); i++) {
            for (int j = 0; j < incoming.size(); j++) {
                double s = scorer.score(i, j);
                if (s > 0) { pairs.add(new int[]{i, j}); scores.add(s); }
            }
        }
        Integer[] order = new Integer[pairs.size()];
        for (int k = 0; k < order.length; k++) order[k] = k;
        // Highest score first; ties keep the documents' own order.
        Arrays.sort(order, Comparator.<Integer>comparingDouble(scores::get).reversed()
                .thenComparingInt(k -> pairs.get(k)[0]).thenComparingInt(k -> pairs.get(k)[1]));

        Map<Integer, Integer> newToOld = new HashMap<>();
        Set<Integer> usedOld = new HashSet<>();
        for (int k : order) {
            int i = pairs.get(k)[0], j = pairs.get(k)[1];
            if (usedOld.contains(i) || newToOld.containsKey(j)) continue;
            usedOld.add(i);
            newToOld.put(j, i);
        }
        List<Match<E, N>> out = new ArrayList<>();
        for (int j = 0; j < incoming.size(); j++) {
            Integer i = newToOld.get(j);
            out.add(new Match<>(i == null ? null : existing.get(i), incoming.get(j)));
        }
        for (int i = 0; i < existing.size(); i++) if (!usedOld.contains(i)) out.add(new Match<>(existing.get(i), null));
        return out;
    }

    /** 2 for the same title, the word overlap (0.5 to 1) for the same paragraphs, else 0. */
    static double score(Key a, Key b) {
        String ta = normalise(a.title()), tb = normalise(b.title());
        if (!ta.isEmpty() && ta.equals(tb)) return 2;
        if (a.paras().isEmpty() || !a.paras().equals(b.paras())) return 0;
        double j = jaccard(words(ta), words(tb));
        return j >= MIN_WORD_OVERLAP ? j : 0;
    }

    public static String normalise(String title) {
        return title == null ? "" : title.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
    }

    private static Set<String> words(String normalised) {
        return normalised.isEmpty() ? Set.of() : new HashSet<>(Arrays.asList(normalised.split(" ")));
    }

    public static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() && b.isEmpty()) return 0;
        Set<String> union = new HashSet<>(a);
        union.addAll(b);
        Set<String> both = new HashSet<>(a);
        both.retainAll(b);
        return (double) both.size() / union.size();
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(30)
    public static final class Description extends PartDescription {
        public Description() {
            super("obligation-matcher", "Keeping a duty's code when the AI reads a document again",
                    "Simplify with AI, when a document that already has duties is read again.",
                    List.of(
                            "A new duty with the same title as an old one, ignoring case, spacing and punctuation, is the same duty.",
                            "Otherwise it is the same duty when it cites the same paragraphs and at least half of the words in the two titles together are shared.",
                            "The closest pairs are matched first, and each duty is matched once at most.",
                            "A matched duty keeps its code and records what changed. An old duty with no match is retired, not deleted. A new duty gets the next unused code."),
                    List.of(
                            "A duty that the AI rewords and moves to another paragraph gets a new code, and the old one is retired.",
                            "Matching goes by words, not meaning."));
        }
    }
}
