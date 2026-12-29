package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Remembers AI duties an editor rejected, split or merged away, so a later AI reading of the same document doesn't add
 * them back. A duty is known by its fingerprint: the paragraph keys its citation names and the words of its title. A new
 * AI duty is held back when it has the same fingerprint, or cites the same paragraphs and shares at least 80% of its
 * title words with a remembered one. Pure.
 */
public final class RejectionMemory {
    private RejectionMemory() {}

    static final double SAME_WORDS = 0.8;

    /** {@code paraKeys}: the citation's paragraph keys, sorted, comma-joined; {@code titleTokens}: the title's words, sorted, space-joined. */
    public record Fingerprint(String paraKeys, String titleTokens, String titleSha) {
        public static Fingerprint of(String para, String title) {
            String keys = para == null ? "" : Arrays.stream(para.split(",")).map(ParagraphIndex::key).filter(s -> !s.isEmpty())
                    .distinct().sorted().collect(Collectors.joining(","));
            String tokens = String.join(" ", new TreeSet<>(words(title)));
            return new Fingerprint(keys.length() > 200 ? keys.substring(0, 200) : keys, tokens, QuoteSpan.sha(tokens));
        }
    }

    /** True when {@code incoming} is one of the remembered duties. */
    public static boolean remembered(Fingerprint incoming, Collection<Fingerprint> memory) {
        for (Fingerprint m : memory) {
            if (!m.paraKeys().equals(incoming.paraKeys())) continue;
            if (m.titleSha().equals(incoming.titleSha())) return true;
            if (ObligationMatcher.jaccard(split(m.titleTokens()), split(incoming.titleTokens())) >= SAME_WORDS) return true;
        }
        return false;
    }

    static Set<String> words(String title) {
        String n = ObligationMatcher.normalise(title);
        return n.isEmpty() ? Set.of() : new HashSet<>(Arrays.asList(n.split(" ")));
    }

    private static Set<String> split(String tokens) {
        return tokens.isEmpty() ? Set.of() : new HashSet<>(Arrays.asList(tokens.split(" ")));
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(33)
    public static final class Description extends PartDescription {
        public Description() {
            super("rejection-memory", "Not adding back what an editor took out, and keeping an editor's edits",
                    "Simplify with AI, when a document an editor has worked on is read again.",
                    List.of(
                            "When an editor rejects an AI duty, splits it or merges it into another, its cited paragraphs and title words are remembered.",
                            "A new AI duty that cites the same paragraphs and has the same title words, or shares at least 80% of them, is not added.",
                            "Fields an editor changed (title, plain line, due wording, citation, address, duty type, who does it, who must do it) are locked: a new reading changes the other fields only.",
                            "A duty with locked fields is matched by the AI's own title and citation. A duty an editor edited or checked is never retired by a reading that doesn't find it again.",
                            "A reject waiting for its second check is left as it is by a new reading: neither changed nor retired.",
                            "A duty an editor checked stays in the register even when the rules read its sentence as someone else's duty; only an editor changes who must do it.",
                            "Taking a reject back stops remembering it."),
                    List.of(
                            "A rejected duty the AI rewords a lot, or cites under another paragraph, is not recognised and comes back as a new AI draft.",
                            "Matching goes by words, not meaning."));
        }
    }
}
