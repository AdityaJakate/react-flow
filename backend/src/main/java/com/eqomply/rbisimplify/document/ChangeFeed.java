package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.document.Dtos.SiteChangeView;
import com.eqomply.rbisimplify.match.MatchService;
import com.eqomply.rbisimplify.match.ProfileMatch;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The register's changes across the site, newest first: what the Overview shows "since your last visit". Only
 * published documents count, both the obligation's own and the one that caused the change. With a profile, only
 * obligations whose document applies to it (applies or partly, as on the documents page). Left out: the rows V38
 * back-filled for every obligation already there (actor "migration"; they record no change at that moment) and
 * reviews, which change nothing in the register.
 */
@Service
public class ChangeFeed {
    public static final int DEFAULT_LIMIT = 100;
    public static final int MAX_LIMIT = 200;

    private static final String SELECT = """
            select o.code, o.title, c.kind, c.effective_from, c.changed_at, c.detail -> 'fields',
                   cd.code, coalesce(cd.short_title, cd.title)
              from obligation_change c
              join obligation o on o.id = c.obligation_id
              join document od on od.id = o.document_id
              join document cd on cd.id = c.document_id
             where c.changed_at > ? and c.actor <> 'migration' and c.kind <> 'reviewed'
               and od.published and cd.published %s
             order by c.changed_at desc, c.id desc
             limit ?""";

    private final JdbcTemplate jdbc;
    private final MatchService matches;
    private final ObjectMapper json;

    public ChangeFeed(JdbcTemplate jdbc, MatchService matches, ObjectMapper json) {
        this.jdbc = jdbc; this.matches = matches; this.json = json;
    }

    /**
     * @param since  an ISO-8601 instant ("2026-12-01T00:00:00Z"); changes made after it
     * @param limit  1 to {@value #MAX_LIMIT}
     * @throws IllegalArgumentException for a missing or unreadable {@code since} or a limit out of range (a 400)
     */
    public List<SiteChangeView> since(String since, int limit, Map<String, Object> profile) {
        Timestamp after = Timestamp.from(instant(since));
        if (limit < 1 || limit > MAX_LIMIT) throw new IllegalArgumentException("limit must be from 1 to " + MAX_LIMIT + ".");
        Optional<ProfileMatch> match = matches.forProfile(profile);
        if (match.isEmpty()) return jdbc.query(SELECT.formatted(""), this::row, after, limit);
        Long[] applying = applyingDocumentIds(match.get()).toArray(Long[]::new);
        return jdbc.query(con -> {
            var ps = con.prepareStatement(SELECT.formatted("and o.document_id = any(?)"));
            Array ids = con.createArrayOf("bigint", applying);
            ps.setTimestamp(1, after);
            ps.setArray(2, ids);
            ps.setInt(3, limit);
            return ps;
        }, this::row);
    }

    /** For the changes export: up to {@code limit} changes after {@code after}, as {@link #since} reads them. */
    public List<SiteChangeView> after(Instant after, int limit, Map<String, Object> profile) {
        Timestamp at = Timestamp.from(after);
        Optional<ProfileMatch> match = matches.forProfile(profile);
        if (match.isEmpty()) return jdbc.query(SELECT.formatted(""), this::row, at, limit);
        Long[] applying = applyingDocumentIds(match.get()).toArray(Long[]::new);
        return jdbc.query(con -> {
            var ps = con.prepareStatement(SELECT.formatted("and o.document_id = any(?)"));
            ps.setTimestamp(1, at);
            ps.setArray(2, con.createArrayOf("bigint", applying));
            ps.setInt(3, limit);
            return ps;
        }, this::row);
    }

    private static Instant instant(String since) {
        if (since == null || since.isBlank()) throw new IllegalArgumentException("since is required, as an instant such as 2026-12-01T00:00:00Z.");
        try {
            return Instant.parse(since.strip());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("since must be an instant such as 2026-12-01T00:00:00Z.");
        }
    }

    /** The published documents whose own rule matches the profile: one read of every document's rule. */
    private List<Long> applyingDocumentIds(ProfileMatch match) {
        List<Long> out = new ArrayList<>();
        jdbc.query("select id, applicability::text from document where published", rs -> {
            if (match.applies(read(rs.getString(2)))) out.add(rs.getLong(1));
        });
        return out;
    }

    private SiteChangeView row(ResultSet rs, int i) throws SQLException {
        java.sql.Date from = rs.getDate(4);
        return new SiteChangeView(rs.getString(1), rs.getString(2), rs.getString(3), from == null ? null : from.toLocalDate(),
                rs.getTimestamp(5).toInstant(), read(rs.getString(6)), rs.getString(7), rs.getString(8));
    }

    /** A JSON column, or null when it is SQL null or JSON null. */
    private JsonNode read(String text) {
        if (text == null) return null;
        try {
            JsonNode n = json.readTree(text);
            return n == null || n.isNull() ? null : n;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored JSON is not readable: " + text, e);
        }
    }
}
