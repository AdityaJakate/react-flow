package com.eqomply.rbisimplify.obligation;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Reads {@link CitedText} from the database for the quote check and the AI due and duty type pass, so both look for
 * a citation's words in the same places.
 */
@Component
public class CitedTextReader {
    private final JdbcTemplate jdbc;

    public CitedTextReader(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /**
     * A reading session: which documents have stored text, and which documents each one changes, read once; each
     * document's paragraphs read once, when first asked for.
     */
    public Session open() {
        Set<Long> withText = new HashSet<>(jdbc.queryForList(
                "select distinct document_id from paragraph union select id from document where coalesce(btrim(preamble), '') <> ''", Long.class));
        Map<Long, List<Long>> changes = new HashMap<>();
        jdbc.query("select from_doc_id, to_doc_id from document_link where relation = 'Changes'",
                rs -> { changes.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>()).add(rs.getLong(2)); });
        return new Session(withText, changes);
    }

    /** The most documents' texts one session keeps in memory. */
    static final int MAX_CACHED_TEXTS = 200;

    public final class Session {
        private final Set<Long> withText;
        private final Map<Long, List<Long>> changes;
        /**
         * The texts read so far, the most recently used kept: the morning check and the re-anchor job walk every
         * document with live AI duties, and holding all of RBI's stored text at once would not fit in memory.
         */
        private final Map<Long, ParagraphIndex> indexes = new LinkedHashMap<>(64, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<Long, ParagraphIndex> eldest) { return size() > MAX_CACHED_TEXTS; }
        };

        private Session(Set<Long> withText, Map<Long, List<Long>> changes) {
            this.withText = withText; this.changes = changes;
        }

        /** The document's own stored text; {@link ParagraphIndex#EMPTY} when none is stored. */
        public ParagraphIndex own(long documentId) {
            return withText.contains(documentId) ? indexes.computeIfAbsent(documentId, CitedTextReader.this::index) : ParagraphIndex.EMPTY;
        }

        /** The text a document's citations can be read in; {@link CitedText#NONE} when neither it nor what it changes has any. */
        public CitedText of(long documentId) {
            List<Long> sources = new ArrayList<>();
            if (withText.contains(documentId)) sources.add(documentId);
            for (Long target : changes.getOrDefault(documentId, List.of())) if (withText.contains(target)) sources.add(target);
            return sources.isEmpty() ? CitedText.NONE
                    : new CitedText(sources.stream().map(id -> indexes.computeIfAbsent(id, CitedTextReader.this::index)).toList());
        }
    }

    private ParagraphIndex index(long documentId) {
        List<ParagraphIndex.Para> paras = jdbc.query("""
                select p.no, c.code, c.name, p.body from paragraph p join chapter c on c.id = p.chapter_id
                 where p.document_id = ? order by c.sort_order, p.sort_order""",
                (rs, i) -> new ParagraphIndex.Para(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)), documentId);
        String preamble = jdbc.queryForObject("select preamble from document where id = ?", String.class, documentId);
        return new ParagraphIndex(paras, preamble);
    }
}
