package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.document.Dtos.*;
import com.eqomply.rbisimplify.entitytype.EntityTypeRepository;
import com.eqomply.rbisimplify.impact.ImpactNote;
import com.eqomply.rbisimplify.impact.ImpactNoteService;
import com.eqomply.rbisimplify.regulator.RegulatorRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api")
public class PublicController {
    private final ViewService views;
    private final ProfileParser profiles;
    private final EntityTypeRepository entityTypes;
    private final RegulatorRepository regulators;
    private final JdbcTemplate jdbc;
    private final TextReadDates textReadDates;
    private final ImpactNoteService impactNotes;
    private final ChangeFeed changeFeed;

    public PublicController(ViewService views, ProfileParser profiles, EntityTypeRepository entityTypes,
                            RegulatorRepository regulators, JdbcTemplate jdbc, TextReadDates textReadDates,
                            ImpactNoteService impactNotes, ChangeFeed changeFeed) {
        this.views = views; this.profiles = profiles; this.entityTypes = entityTypes; this.regulators = regulators; this.jdbc = jdbc;
        this.textReadDates = textReadDates; this.impactNotes = impactNotes; this.changeFeed = changeFeed;
    }

    /**
     * Regulators and entity types, with the attribute schema the setup form is built from and each type's coverage,
     * and the day RBI's text was last read (left out when never).
     */
    @GetMapping("/meta")
    public Map<String, Object> meta() {
        List<Map<String, Object>> types = entityTypes.findAllByOrderBySortOrderAsc().stream().map(t -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", t.code); m.put("name", t.name); m.put("description", t.description);
            m.put("regulator", t.regulator.code); m.put("loaded", t.loaded); m.put("attributeSchema", t.attributeSchema);
            m.put("coverage", t.coverage.dbValue());
            return m;
        }).toList();
        List<Map<String, Object>> regs = regulators.findAll().stream()
                .map(r -> Map.<String, Object>of("code", r.code, "name", r.name, "website", r.website)).toList();
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("regulators", regs);
        meta.put("entityTypes", types);
        LocalDate readOn = textReadDates.latest();
        if (readOn != null) meta.put("rbiTextReadOn", readOn);
        return meta;
    }

    /**
     * Everything the overview, documents, obligations and penalties pages need for one profile.
     * With archive=true, every obligation, including those of documents that no longer apply.
     */
    @GetMapping("/view")
    public View view(@RequestParam(required = false) String profile, @RequestParam(defaultValue = "false") boolean archive) {
        return views.view(profiles.parse(profile), archive);
    }

    /** A document's detail as on {@code asOn} (YYYY-MM-DD; today when left out), worked out from the dates we hold. */
    @GetMapping("/documents/{code}")
    public DocumentDetail document(@PathVariable String code, @RequestParam(required = false) String profile,
                                   @RequestParam(required = false) String asOn) {
        return views.detail(code, profiles.parse(profile), AsOnDate.parse(asOn));
    }

    /** Every version of one paragraph, oldest first; {@code address} is the version address, such as c2/5.1. */
    @GetMapping("/documents/{code}/paragraphs/history")
    public ParagraphHistory paragraphHistory(@PathVariable String code, @RequestParam(required = false) String address) {
        return views.paragraphHistory(code, address);
    }

    /** What this document changed in the register: obligations added, changed or retired, newest first. */
    @GetMapping("/documents/{code}/changes")
    public List<ChangeView> changes(@PathVariable String code) {
        return views.changes(code);
    }

    /**
     * Register changes made after {@code since} (an ISO instant), newest first, at most {@code limit} (1 to 200), each
     * with the document that caused it. With a profile, only obligations whose document applies to it.
     */
    @GetMapping("/changes")
    public List<SiteChangeView> siteChanges(@RequestParam(required = false) String since,
                                            @RequestParam(defaultValue = "" + ChangeFeed.DEFAULT_LIMIT) int limit,
                                            @RequestParam(required = false) String profile) {
        return changeFeed.since(since, limit, profiles.parse(profile));
    }

    /** A one-page draft on what this document changes, for the reader's answers. */
    @GetMapping("/documents/{code}/impact")
    public ImpactNote impact(@PathVariable String code, @RequestParam(required = false) String profile) {
        return impactNotes.note(code, profiles.parse(profile));
    }

    @GetMapping("/search")
    public List<SearchHit> search(@RequestParam String q) {
        if (q.isBlank()) return List.of();
        String sql = """
            with query as (select websearch_to_tsquery('english', ?) as q)
            select d.code, d.title, null as para, null as heading,
                   ts_headline('english', coalesce(d.line, d.title), q, 'MaxWords=30,MinWords=10') as snippet,
                   ts_rank(d.search_vector, q) as rank
              from document d, query where d.published and d.search_vector @@ q
            union all
            select d.code, d.title, p.no, p.heading,
                   ts_headline('english', coalesce(p.plain, '') || ' ' || coalesce(p.body, ''), q, 'MaxWords=30,MinWords=10'),
                   ts_rank(p.search_vector, q)
              from paragraph p join document d on d.id = p.document_id, query
             where d.published and p.search_vector @@ q
            order by rank desc limit 30
            """;
        return jdbc.query(sql, (rs, i) -> new SearchHit(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                rs.getString(5), rs.getDouble(6)), q);
    }
}
