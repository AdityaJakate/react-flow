package com.eqomply.rbisimplify.faq;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

/**
 * Keeps rbi_faq and faq_item in line with what was read from RBI. A page whose questions are unchanged (same hash)
 * only gets its read date and listing facts updated, so its question ids, and the links on them, stay; a changed page
 * has its questions replaced whole. RBI's text is stored as read.
 */
@Component
public class FaqStore {
    static final ObjectMapper JSON = new ObjectMapper();
    private static final TypeReference<List<FaqCitation>> CITATIONS = new TypeReference<>() {};

    public enum Outcome { ADDED, CHANGED, UNCHANGED }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public FaqStore(JdbcTemplate jdbc, TransactionTemplate tx) { this.jdbc = jdbc; this.tx = tx; }

    /** Stores one page read on {@code readOn}; {@code listed} gives the index's title and department as fallbacks. */
    public Outcome store(FaqPage page, FaqIndexEntry listed, LocalDate readOn) {
        String title = page.title() != null ? page.title() : listed.title();
        String hash = hash(title, page.items());
        return tx.execute(s -> {
            List<Object[]> old = jdbc.query("select id, content_hash from rbi_faq where external_id = ? for update",
                    (rs, i) -> new Object[]{rs.getLong(1), rs.getString(2)}, page.externalId());
            Date read = Date.valueOf(readOn);
            Date issued = page.issuedOn() == null ? null : Date.valueOf(page.issuedOn());
            if (old.isEmpty()) {
                long id = jdbc.queryForObject("""
                        insert into rbi_faq (external_id, title, department, source_url, pdf_url, issued_on, read_on, content_hash)
                        values (?, ?, ?, ?, ?, ?, ?, ?) returning id""", Long.class,
                        page.externalId(), title, listed.department(), page.url(), page.pdfUrl(), issued, read, hash);
                insertItems(id, page.items());
                return Outcome.ADDED;
            }
            long id = (Long) old.get(0)[0];
            boolean same = hash.equals(old.get(0)[1]);
            jdbc.update("""
                    update rbi_faq set title = ?, department = coalesce(?, department), source_url = ?, pdf_url = ?, issued_on = ?,
                           read_on = ?, content_hash = ?, updated_at = now() where id = ?""",
                    title, listed.department(), page.url(), page.pdfUrl(), issued, read, hash, id);
            if (same) return Outcome.UNCHANGED;
            jdbc.update("delete from faq_item where faq_id = ?", id);
            insertItems(id, page.items());
            return Outcome.CHANGED;
        });
    }

    /**
     * Removes stored pages RBI no longer lists, unless fewer than half of the stored pages were listed (that looks like
     * a cut index rather than RBI removing FAQs). Returns how many were removed, or -1 when removal was held.
     */
    public int removeUnlisted(Set<String> listedIds) {
        Integer stored = jdbc.queryForObject("select count(*) from rbi_faq", Integer.class);
        if (stored == null || stored == 0) return 0;
        if (2 * listedIds.size() < stored) return -1;
        List<String> ids = new ArrayList<>(listedIds);
        return tx.execute(s -> jdbc.update("delete from rbi_faq where not (external_id = any (?))",
                ps -> ps.setArray(1, ps.getConnection().createArrayOf("varchar", ids.toArray()))));
    }

    private void insertItems(long faqId, List<ParsedFaqItem> items) {
        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            ParsedFaqItem it = items.get(i);
            rows.add(new Object[]{faqId, i + 1, it.no(), it.section(), it.question(), it.answer(), json(it.citations())});
        }
        jdbc.batchUpdate("insert into faq_item (faq_id, sort_order, no, section, question, answer, citations) values (?, ?, ?, ?, ?, ?, ?::jsonb)", rows);
    }

    static String json(List<FaqCitation> citations) {
        try {
            return JSON.writeValueAsString(citations);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    static List<FaqCitation> citations(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return JSON.readValue(json, CITATIONS);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Bad faq_item.citations: " + e.getMessage(), e);
        }
    }

    /** The page's questions as read, so an unchanged page can be told apart without comparing row by row. */
    static String hash(String title, List<ParsedFaqItem> items) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update(String.valueOf(title).getBytes(StandardCharsets.UTF_8));
            for (ParsedFaqItem it : items) {
                sha.update(("\u0000" + it.no() + "\u0001" + it.section() + "\u0001" + it.question() + "\u0001" + it.answer()
                        + "\u0001" + json(it.citations())).getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(sha.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
