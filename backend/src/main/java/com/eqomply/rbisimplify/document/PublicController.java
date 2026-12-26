package com.eqomply.rbisimplify.document;

import com.eqomply.rbisimplify.document.Dtos.*;
import com.eqomply.rbisimplify.entitytype.EntityTypeRepository;
import com.eqomply.rbisimplify.regulator.RegulatorRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api")
public class PublicController {
    private final ViewService views;
    private final ProfileParser profiles;
    private final EntityTypeRepository entityTypes;
    private final RegulatorRepository regulators;
    private final JdbcTemplate jdbc;

    public PublicController(ViewService views, ProfileParser profiles, EntityTypeRepository entityTypes,
                            RegulatorRepository regulators, JdbcTemplate jdbc) {
        this.views = views; this.profiles = profiles; this.entityTypes = entityTypes; this.regulators = regulators; this.jdbc = jdbc;
    }

    /** Regulators and entity types, with the attribute schema the setup form is built from. */
    @GetMapping("/meta")
    public Map<String, Object> meta() {
        List<Map<String, Object>> types = entityTypes.findAllByOrderBySortOrderAsc().stream().map(t -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", t.code); m.put("name", t.name); m.put("description", t.description);
            m.put("regulator", t.regulator.code); m.put("loaded", t.loaded); m.put("attributeSchema", t.attributeSchema);
            return m;
        }).toList();
        List<Map<String, Object>> regs = regulators.findAll().stream()
                .map(r -> Map.<String, Object>of("code", r.code, "name", r.name, "website", r.website)).toList();
        return Map.of("regulators", regs, "entityTypes", types);
    }

    /**
     * Everything the overview, documents, obligations and penalties pages need for one profile.
     * With archive=true, every obligation, including those of documents that no longer apply.
     */
    @GetMapping("/view")
    public View view(@RequestParam(required = false) String profile, @RequestParam(defaultValue = "false") boolean archive) {
        return views.view(profiles.parse(profile), archive);
    }

    @GetMapping("/documents/{code}")
    public DocumentDetail document(@PathVariable String code, @RequestParam(required = false) String profile) {
        return views.detail(code, profiles.parse(profile));
    }

    /** What this document changed in the register: obligations added, changed or retired, newest first. */
    @GetMapping("/documents/{code}/changes")
    public List<ChangeView> changes(@PathVariable String code) {
        return views.changes(code);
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
