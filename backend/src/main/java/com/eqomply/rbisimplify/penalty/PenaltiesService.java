package com.eqomply.rbisimplify.penalty;

import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DtoMapper;
import com.eqomply.rbisimplify.document.Dtos.PenaltyNote;
import com.eqomply.rbisimplify.document.ViewService;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.ObligationRepository;
import com.eqomply.rbisimplify.penalty.PenaltyDtos.Power;
import com.eqomply.rbisimplify.penalty.PenaltyDtos.Result;
import com.eqomply.rbisimplify.penalty.PenaltyDtos.Row;
import com.eqomply.rbisimplify.penalty.PenaltyListing.Entry;
import com.eqomply.rbisimplify.penalty.PenaltyThemes.Duty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** The penalties page: every loaded penalty with our mapping of entity group and theme, filtered as asked. */
@Service
@Transactional(readOnly = true)
public class PenaltiesService {
    static final String OUR_MAPPING = "OUR_MAPPING";

    private final PenaltyRepository penalties;
    private final ObligationRepository obligations;
    private final JdbcTemplate jdbc;

    public PenaltiesService(PenaltyRepository penalties, ObligationRepository obligations, JdbcTemplate jdbc) {
        this.penalties = penalties; this.obligations = obligations; this.jdbc = jdbc;
    }

    /** {@code group} and {@code theme} null = no filter. */
    public Result list(EntityGroup group, String theme) {
        Map<Long, List<Duty>> dutiesByDocument = new HashMap<>();
        List<Entry> entries = new ArrayList<>();
        for (Penalty p : penalties.findAllByOrderByOrderDateDesc()) {
            EntityGroup g = EntityGroup.of(p.entityName);
            entries.add(new Entry(row(p, g, p.document == null ? List.of()
                    : dutiesByDocument.computeIfAbsent(p.document.id, k -> duties(p.document))), g));
        }
        return PenaltyListing.of(entries, checkedPowers(), group, theme);
    }

    private static Row row(Penalty p, EntityGroup g, List<Duty> duties) {
        Document d = p.document;
        String title = d == null ? null : DtoMapper.shortTitle(d);
        List<PenaltyNote> textSays = d == null ? List.of() : ViewService.penaltyNotes(d).stream()
                .filter(n -> PenaltyNoteKind.DIRECTION_POWER.value().equals(n.kind())).toList();
        boolean hasPara = p.para != null && !p.para.isBlank();
        return new Row(p.code, p.orderDate, p.pressDate, p.pressUrl, p.entityName, p.amountLakh, p.finding,
                d == null ? null : d.code, title, p.para, p.ruleNote, p.steps, g.name(), g.label(),
                PenaltyThemes.of(d == null ? null : d.code, title, p.para, duties), hasPara ? OUR_MAPPING : null, textSays);
    }

    private List<Duty> duties(Document d) {
        return obligations.findByDocumentOrderBySortOrder(d).stream().filter(o -> !o.retired())
                .map(o -> new Duty(o.para, o.dutyType == null ? null : o.dutyType.dbValue())).toList();
    }

    /** Verified sections only: a row not checked against the Act's text is never shown. */
    private Map<EntityGroup, List<Power>> checkedPowers() {
        Map<EntityGroup, List<Power>> out = new EnumMap<>(EntityGroup.class);
        jdbc.query("select entity_group, act, section, label, source_url, read_on from penalty_power where checked order by id",
                rs -> {
                    out.computeIfAbsent(EntityGroup.valueOf(rs.getString(1)), k -> new ArrayList<>()).add(new Power(
                            rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getDate(6).toLocalDate()));
                });
        return out;
    }
}
