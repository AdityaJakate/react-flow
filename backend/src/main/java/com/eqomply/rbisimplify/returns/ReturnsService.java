package com.eqomply.rbisimplify.returns;

import com.eqomply.rbisimplify.common.DbValued;
import com.eqomply.rbisimplify.common.IndependenceLine;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.common.PublicLinks;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.export.IcsWriter;
import com.eqomply.rbisimplify.export.IcsWriter.CalendarEvent;
import com.eqomply.rbisimplify.obligation.DueFrequency;
import com.eqomply.rbisimplify.obligation.DueRule;
import com.eqomply.rbisimplify.obligation.DueText;
import com.eqomply.rbisimplify.obligation.ParagraphIndex;
import com.eqomply.rbisimplify.obligation.QuoteVerifier;
import com.eqomply.rbisimplify.document.ComputedStatus;
import com.eqomply.rbisimplify.document.DocumentStatusService;
import com.eqomply.rbisimplify.match.MatchService;
import com.eqomply.rbisimplify.match.ProfileMatch;
import com.eqomply.rbisimplify.match.ProfileQuestions;
import com.eqomply.rbisimplify.obligation.DueKind;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.Register;
import com.eqomply.rbisimplify.returns.ReturnDtos.Due;
import com.eqomply.rbisimplify.returns.ReturnDtos.Duty;
import com.eqomply.rbisimplify.returns.ReturnDtos.Result;
import com.eqomply.rbisimplify.returns.ReturnDtos.ReturnRow;
import com.eqomply.rbisimplify.returns.ReturnDtos.Source;
import com.eqomply.rbisimplify.returns.ReturnFilers.Type;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * RBI's list of returns for a reader: with an entity type, only the returns whose filers (as {@link ReturnFilers}
 * reads RBI's words) include that type, and only the duties whose document applies to the reader; each return with
 * the live register duties that name it. RBI's list gives no due dates, so none is given.
 */
@Service
public class ReturnsService {
    public static final String NOTE = "RBI's list gives no due dates. Where an editor has read one from RBI's text, it shows here; otherwise check the paragraph.";

    private final JdbcTemplate jdbc;
    private final MatchService matches;
    private final DocumentStatusService statuses;
    private final ObjectMapper json;
    private final DocumentRepository documents;
    private final PublicLinks links;
    private final Clock clock;

    public ReturnsService(JdbcTemplate jdbc, MatchService matches, DocumentStatusService statuses, ObjectMapper json,
                          DocumentRepository documents, PublicLinks links, Clock clock) {
        this.jdbc = jdbc; this.matches = matches; this.statuses = statuses; this.json = json; this.documents = documents;
        this.links = links; this.clock = clock;
    }

    /** A stored return, with its checked due rule (null when not checked). */
    record Stored(long id, String sno, String code, String name, String frequency, String department, String filer,
                  String mode, String entityGroup, String footnote, String sourceUrl, LocalDate readOn, StoredDue due) {}

    /** The editor's rule and where it comes from. {@code documentId} may be null if the document was removed. */
    record StoredDue(DueRule rule, Long documentId, String documentCode, String documentTitle, String documentUrl, String checkedBy,
                     Instant checkedAt) {}

    private static final String SELECT = """
            select r.id, r.sno, r.code, r.name, r.frequency, r.department, r.filer, r.mode, r.entity_group, r.footnote,
                   r.source_url, r.read_on, r.due_kind, r.due_frequency, r.due_within_days, r.due_event, r.due_on,
                   r.due_reference, r.due_text, r.due_para, r.due_doc_id, d.code, coalesce(d.short_title, d.title),
                   r.checked_by, r.checked_at, d.source_url
              from rbi_return r left join document d on d.id = r.due_doc_id""";

    @Transactional(readOnly = true)
    public Result list(Map<String, Object> profile) {
        Object typeCode = profile.get(ProfileQuestions.ENTITY_TYPE);
        Optional<Type> type = typeCode == null ? Optional.empty() : type(typeCode.toString());
        Map<Long, List<Duty>> duties = liveDuties(matches.forProfile(profile));
        LocalDate today = statuses.today();
        Map<Long, ParagraphIndex> texts = new HashMap<>();
        List<ReturnRow> rows = new ArrayList<>();
        Set<String> linked = new HashSet<>();
        for (Stored r : stored(null)) {
            Set<Type> types = ReturnFilers.entityTypes(r.filer());
            if (typeCode != null && (type.isEmpty() || !types.contains(type.get()))) continue;
            List<Duty> ds = duties.getOrDefault(r.id(), List.of());
            ds.forEach(d -> linked.add(d.code()));
            rows.add(row(r, types, ds, today, texts));
        }
        int checked = (int) rows.stream().filter(r -> r.due() != null).count();
        return new Result(typeCode == null ? null : typeCode.toString(), rows.size(), linked.size(), rows, sources(), NOTE, checked);
    }

    /** One return as the list shows it, without duties. @throws NotFoundException for an unknown id */
    @Transactional(readOnly = true)
    public ReturnRow one(long id) {
        Stored r = stored(id).stream().findFirst().orElseThrow(() -> new NotFoundException("Return " + id));
        return row(r, ReturnFilers.entityTypes(r.filer()), List.of(), statuses.today(), new HashMap<>());
    }

    static final String CALENDAR_NAME = "RBI returns: checked due dates";

    /** The returns that the reader's entity type files, with a checked rule that gives calendar dates, as events. */
    @Transactional(readOnly = true)
    public String calendar(Map<String, Object> profile) {
        Object typeCode = profile.get(ProfileQuestions.ENTITY_TYPE);
        Optional<Type> type = typeCode == null ? Optional.empty() : type(typeCode.toString());
        LocalDate today = statuses.today();
        List<CalendarEvent> events = new ArrayList<>();
        for (Stored r : stored(null)) {
            if (r.due() == null) continue;
            if (typeCode != null && (type.isEmpty() || !ReturnFilers.entityTypes(r.filer()).contains(type.get()))) continue;
            events.addAll(ReturnCalendar.events(entry(r, today), r.due().rule(), today));
        }
        events.sort(Comparator.comparing(CalendarEvent::on).thenComparing(CalendarEvent::uid));
        return IcsWriter.write(CALENDAR_NAME, clock.instant(), events);
    }

    private ReturnCalendar.Entry entry(Stored r, LocalDate today) {
        StoredDue d = r.due();
        List<String> lines = new ArrayList<>();
        lines.add("When it is due: " + d.rule().text() + (d.documentTitle() == null ? "." : " (para " + d.rule().para() + " of "
                + d.documentTitle() + ")."));
        lines.add("Checked by " + d.checkedBy() + " on " + DueText.date(LocalDate.ofInstant(d.checkedAt(), clock.getZone())) + ".");
        lines.add("Return: " + r.name() + (r.filer() == null ? "" : ". Filed by: " + r.filer()) + ".");
        lines.add(IndependenceLine.text(null));
        String here = d.documentCode() == null ? null : links.document(d.documentCode());
        String url = here != null ? here : d.documentUrl() != null ? d.documentUrl() : r.sourceUrl();
        return new ReturnCalendar.Entry(r.sno(), "Due: " + summaryName(r.code(), r.name()), String.join("\n", lines), url);
    }

    /** "DNBS01 Important ..." once: RBI's name often starts with the code already. */
    static String summaryName(String code, String name) {
        String n = shortName(name);
        return code == null || n.toUpperCase(java.util.Locale.ROOT).startsWith(code.toUpperCase(java.util.Locale.ROOT)) ? n : code + " " + n;
    }

    /** A summary line stays short: RBI's name up to 120 characters, cut at a word. */
    static String shortName(String name) {
        if (name.length() <= 120) return name;
        int cut = name.lastIndexOf(' ', 117);
        return name.substring(0, cut > 60 ? cut : 117) + "...";
    }

    private ReturnRow row(Stored r, Set<Type> types, List<Duty> duties, LocalDate today, Map<Long, ParagraphIndex> texts) {
        return new ReturnRow(r.id(), r.sno(), r.code(), r.name(), r.frequency(), r.department(), r.filer(), r.mode(),
                r.entityGroup(), r.footnote(), types.stream().map(Enum::name).toList(), r.sourceUrl(), r.readOn(), duties,
                due(r.due(), today, texts));
    }

    private Due due(StoredDue d, LocalDate today, Map<Long, ParagraphIndex> texts) {
        if (d == null) return null;
        DueRule rule = d.rule();
        Boolean found = null;
        if (d.documentId() != null) {
            ParagraphIndex index = texts.computeIfAbsent(d.documentId(),
                    id -> documents.findById(id).map(ParagraphIndex::of).orElse(ParagraphIndex.EMPTY));
            List<String> sources = index.sourcesFor(rule.para());
            if (!sources.isEmpty()) found = QuoteVerifier.verify(rule.text(), sources) == QuoteVerifier.Result.VERIFIED;
        }
        return new Due(rule.kind().dbValue(), rule.frequency() == null ? null : rule.frequency().dbValue(), rule.withinDays(),
                rule.event(), rule.dueOn(), rule.referenceDate(), rule.text(), rule.para(), d.documentCode(), d.documentTitle(),
                DueText.withReference(rule, today), DueText.dueDateOf(rule, today), found, ReturnCalendar.inCalendar(rule, today),
                d.checkedBy(), d.checkedAt());
    }

    /** Stored returns in RBI's S.No. order; one when {@code id} is given. */
    private List<Stored> stored(Long id) {
        String sql = id == null ? SELECT : SELECT + " where r.id = ?";
        Object[] args = id == null ? new Object[0] : new Object[]{id};
        return jdbc.query(sql, (rs, i) -> {
            StoredDue due = null;
            if (rs.getString(13) != null) {
                DueRule rule = new DueRule(DbValued.fromDb(DueKind.class, rs.getString(13)),
                        rs.getString(14) == null ? null : DbValued.fromDb(DueFrequency.class, rs.getString(14)),
                        (Integer) rs.getObject(15), rs.getString(16), date(rs.getDate(17)), null, rs.getString(18),
                        rs.getString(19), rs.getString(20));
                due = new StoredDue(rule, (Long) rs.getObject(21), rs.getString(22), rs.getString(23), rs.getString(26),
                        rs.getString(24), rs.getTimestamp(25).toInstant());
            }
            return new Stored(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                    rs.getString(6), rs.getString(7), rs.getString(8), rs.getString(9), rs.getString(10), rs.getString(11),
                    rs.getDate(12).toLocalDate(), due);
        }, args).stream().sorted(Comparator.comparing(s -> new BigSno(s.sno()))).toList();
    }

    private static LocalDate date(java.sql.Date d) { return d == null ? null : d.toLocalDate(); }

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
