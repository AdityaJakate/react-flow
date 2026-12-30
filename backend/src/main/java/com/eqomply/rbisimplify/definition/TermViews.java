package com.eqomply.rbisimplify.definition;

import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.Dtos.TermRef;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.*;

/** Reads defined terms for views ({@link DefinedTerms} writes them): a document's terms, and the terms each duty uses. */
@Component
public class TermViews {
    /** How much of a definition views carry. */
    public static final int TEXT_MAX = 300;

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public TermViews(JdbcTemplate jdbc) { this.jdbc = jdbc; this.named = new NamedParameterJdbcTemplate(jdbc); }

    /** GET /api/documents/{code}/terms: the terms a published document defines, in text order. */
    public List<TermRef> ofDocument(String code) {
        Long id = jdbc.query("select id from document where code = ? and published", rs -> rs.next() ? rs.getLong(1) : null, code);
        if (id == null) throw new NotFoundException("Document " + code);
        return jdbc.query("select term, address, body from defined_term where document_id = ? order by id",
                (rs, i) -> ref(rs.getString(1), rs.getString(2), rs.getString(3)), id);
    }

    /** The terms each of these duties uses, by code; a duty that uses none is left out. */
    public Map<String, List<TermRef>> ofDuties(Collection<String> codes) {
        if (codes == null || codes.isEmpty()) return Map.of();
        Map<String, List<TermRef>> out = new HashMap<>();
        named.query("""
                select ot.obligation_code, t.term, t.address, t.body from obligation_term ot join defined_term t on t.id = ot.defined_term_id
                 where ot.obligation_code in (:codes) order by ot.obligation_code, t.id""", new MapSqlParameterSource("codes", codes),
                rs -> { out.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(ref(rs.getString(2), rs.getString(3), rs.getString(4))); });
        return out;
    }

    static TermRef ref(String term, String address, String body) {
        String text = body == null ? "" : body.strip();
        if (text.length() > TEXT_MAX) text = text.substring(0, TEXT_MAX);
        return new TermRef(term, address, text);
    }

}
