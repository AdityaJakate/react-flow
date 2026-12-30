package com.eqomply.rbisimplify.successor;

import com.eqomply.rbisimplify.document.Dtos.SuccessorView;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Array;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

/** Where retired duties went, as readers see it ({@link SuccessorView}): read in one query for a page of duties. */
@Component
public class SuccessorLines {
    private static final String SELECT = """
            select s.retired_code, s.kind, s.successor_code, so.title, sd.code, coalesce(sd.short_title, sd.title), s.effective_on,
                   s.decided_by, s.note
              from obligation_successor s
              left join obligation so on so.code = s.successor_code
              left join document sd on sd.id = so.document_id
            """;

    private final JdbcTemplate jdbc;

    public SuccessorLines(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** Every recorded successor, by retired duty code. */
    public Map<String, SuccessorView> all() {
        Map<String, SuccessorView> out = new HashMap<>();
        jdbc.query(SELECT, rs -> { out.put(rs.getString(1), view(rs)); });
        return out;
    }

    /** The recorded successors of these duties, by code; duties with none are left out. */
    public Map<String, SuccessorView> forCodes(Collection<String> codes) {
        if (codes.isEmpty()) return Map.of();
        Map<String, SuccessorView> out = new HashMap<>();
        jdbc.query(con -> {
            var ps = con.prepareStatement(SELECT + " where s.retired_code = any(?)");
            Array a = con.createArrayOf("varchar", codes.toArray(String[]::new));
            ps.setArray(1, a);
            return ps;
        }, rs -> { out.put(rs.getString(1), view(rs)); });
        return out;
    }

    /** Each duty's own document: its code and short title, by duty code. */
    public Map<String, String[]> ownDocuments(Collection<String> codes) {
        if (codes.isEmpty()) return Map.of();
        Map<String, String[]> out = new HashMap<>();
        jdbc.query(con -> {
            var ps = con.prepareStatement("select o.code, d.code, coalesce(d.short_title, d.title) from obligation o join document d on d.id = o.document_id where o.code = any(?)");
            ps.setArray(1, con.createArrayOf("varchar", codes.toArray(String[]::new)));
            return ps;
        }, rs -> { out.put(rs.getString(1), new String[]{rs.getString(2), rs.getString(3)}); });
        return out;
    }

    public Optional<SuccessorView> of(String code) {
        return Optional.ofNullable(forCodes(List.of(code)).get(code));
    }

    static SuccessorView view(ResultSet rs) throws SQLException {
        SuccessorRules.Kind kind = SuccessorRules.Kind.of(rs.getString(2));
        String code = rs.getString(3);
        Date on = rs.getDate(7);
        java.time.LocalDate day = on == null ? null : on.toLocalDate();
        boolean names = kind.namesSuccessor() && code != null;
        return new SuccessorView(kind.value, names ? code : null, names ? rs.getString(4) : null, names ? rs.getString(5) : null,
                names ? rs.getString(6) : null, day, rs.getString(8), rs.getString(9), SuccessorRules.line(kind, code, day));
    }

    /** "Carried into ai-md-1-7: Report frauds within 7 days", for the CSV's Replaced by column. */
    public static String replacedBy(SuccessorView s) {
        if (s == null) return SuccessorRules.line(SuccessorRules.Kind.UNKNOWN, null, null);
        return s.code() != null && s.title() != null ? s.line() + ": " + s.title() : s.line();
    }

    /** "Carried into ai-md-1-7 (Report frauds within 7 days).", for the calendar and the email. */
    public static String sentence(SuccessorView s) {
        if (s == null) return SuccessorRules.line(SuccessorRules.Kind.UNKNOWN, null, null) + ".";
        return s.code() != null && s.title() != null ? s.line() + " (" + s.title() + ")." : s.line() + ".";
    }
}
