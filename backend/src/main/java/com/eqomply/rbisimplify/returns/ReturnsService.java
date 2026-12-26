package com.eqomply.rbisimplify.returns;

import com.eqomply.rbisimplify.common.DbValued;
import com.eqomply.rbisimplify.document.ComputedStatus;
import com.eqomply.rbisimplify.document.DocumentStatusService;
import com.eqomply.rbisimplify.match.MatchService;
import com.eqomply.rbisimplify.match.ProfileMatch;
import com.eqomply.rbisimplify.match.ProfileQuestions;
import com.eqomply.rbisimplify.obligation.DueKind;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.Register;
import com.eqomply.rbisimplify.returns.ReturnDtos.Duty;
import com.eqomply.rbisimplify.returns.ReturnDtos.Result;
import com.eqomply.rbisimplify.returns.ReturnDtos.ReturnRow;
import com.eqomply.rbisimplify.returns.ReturnDtos.Source;
import com.eqomply.rbisimplify.returns.ReturnFilers.Type;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.*;

/**
 * RBI's list of returns for a reader: with an entity type, only the returns whose filers (as {@link ReturnFilers}
 * reads RBI's words) include that type, and only the duties whose document applies to the reader; each return with
 * the live register duties that name it. RBI's list gives no due dates, so none is given.
 */
@Service
public class ReturnsService {
    public static final String NOTE = "RBI's list gives no due dates. Check the paragraph for when each is due.";

    private final JdbcTemplate jdbc;
    private final MatchService matches;
    private final DocumentStatusService statuses;
    private final ObjectMapper json;

    public ReturnsService(JdbcTemplate jdbc, MatchService matches, DocumentStatusService statuses, ObjectMapper json) {
        this.jdbc = jdbc; this.matches = matches; this.statuses = statuses; this.json = json;
    }

    private record Stored(long id, String sno, String code, String name, String frequency, String department, String filer,
                          String mode, String entityGroup, String footnote, String sourceUrl, LocalDate readOn) {}

    public Result list(Map<String, Object> profile) {
        Object typeCode = profile.get(ProfileQuestions.ENTITY_TYPE);
        Optional<Type> type = typeCode == null ? Optional.empty() : type(typeCode.toString());
        Map<Long, List<Duty>> duties = liveDuties(matches.forProfile(profile));
        List<Stored> stored = jdbc.query("""
                select id, sno, code, name, frequency, department, filer, mode, entity_group, footnote, source_url, read_on
                  from rbi_return""", (rs, i) -> new Stored(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                rs.getString(5), rs.getString(6), rs.getString(7), rs.getString(8), rs.getString(9), rs.getString(10),
                rs.getString(11), rs.getDate(12).toLocalDate()));
        List<ReturnRow> rows = new ArrayList<>();
        Set<String> linked = new HashSet<>();
        for (Stored r : stored.stream().sorted(Comparator.comparing(s -> new BigSno(s.sno()))).toList()) {
            Set<Type> types = ReturnFilers.entityTypes(r.filer());
            if (typeCode != null && (type.isEmpty() || !types.contains(type.get()))) continue;
            List<Duty> ds = duties.getOrDefault(r.id(), List.of());
            ds.forEach(d -> linked.add(d.code()));
            rows.add(new ReturnRow(r.id(), r.sno(), r.code(), r.name(), r.frequency(), r.department(), r.filer(), r.mode(),
                    r.entityGroup(), r.footnote(), types.stream().map(Enum::name).toList(), r.sourceUrl(), r.readOn(), ds));
        }
        return new Result(typeCode == null ? null : typeCode.toString(), rows.size(), linked.size(), rows, sources(), NOTE);
    }

    /** RBI's S.No. in number order: 2 before 10, 226.1 after 226. */
    private record BigSno(String sno) implements Comparable<BigSno> {
        @Override public int compareTo(BigSno o) { return new BigDecimal(sno).compareTo(new BigDecimal(o.sno)); }
    }

    private static Optional<Type> type(String code) {
        return Arrays.stream(Type.values()).filter(t -> t.name().equals(code)).findFirst();
    }

    /** By return id, the duties in the register that name it (and, with a profile, whose document applies), by code. */
    private Map<Long, List<Duty>> liveDuties(Optional<ProfileMatch> match) {
        DocumentStatusService.Statuses today = statuses.all();
        Map<Long, Boolean> applies = new HashMap<>();
        Map<Long, List<Duty>> out = new HashMap<>();
        jdbc.query("""
                select r.return_id, o.code, o.title, o.para, o.due_kind, o.retired_at, d.id, d.code, coalesce(d.short_title, d.title),
                       d.applicability::text
                  from obligation_return r
                  join obligation o on o.id = r.obligation_id
                  join document d on d.id = o.document_id
                 where d.published
                 order by o.code""", rs -> {
            long docId = rs.getLong(7);
            ComputedStatus status = today.byId().get(docId);
            if (!Register.counts(obligation(rs.getString(5), rs.getTimestamp(6)), status != null && status.live())) return;
            if (match.isPresent()) {
                String rule = rs.getString(10);
                if (!applies.computeIfAbsent(docId, k -> match.get().applies(read(rule)))) return;
            }
            out.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                    .add(new Duty(rs.getString(2), rs.getString(3), rs.getString(8), rs.getString(9), rs.getString(4)));
        });
        return out;
    }

    /** Only what {@link Register#counts} reads. */
    private static Obligation obligation(String dueKind, Timestamp retiredAt) {
        Obligation o = new Obligation();
        o.dueKind = DbValued.fromDb(DueKind.class, dueKind);
        o.retiredAt = retiredAt == null ? null : retiredAt.toInstant();
        return o;
    }

    private List<Source> sources() {
        return jdbc.query("select source_url, max(read_on), count(*) from rbi_return group by source_url order by source_url",
                (rs, i) -> new Source(rs.getString(1), rs.getDate(2).toLocalDate(), rs.getInt(3)));
    }

    private JsonNode read(String text) {
        if (text == null) return null;
        try {
            return json.readTree(text);
        } catch (Exception e) {
            throw new IllegalStateException("A document's applicability is not JSON: " + text, e);
        }
    }
}
