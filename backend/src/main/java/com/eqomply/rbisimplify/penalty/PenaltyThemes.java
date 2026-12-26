package com.eqomply.rbisimplify.penalty;

import com.eqomply.rbisimplify.obligation.DutyLabels;
import com.eqomply.rbisimplify.obligation.PenalisedTheme;
import com.eqomply.rbisimplify.penalty.PenaltyDtos.ThemeRef;

import java.util.*;

/**
 * A penalty's themes, our mapping: the document it was imposed under, and the duty types of that document's duties
 * that cite the penalty's paragraph (none when the penalty names no paragraph, since every duty would then count).
 * Paragraphs match as the penalised-theme mark does ("41" covers "41(1)"). Pure.
 */
public final class PenaltyThemes {
    private PenaltyThemes() {}

    public static final String DOCUMENT_PREFIX = "doc:";
    public static final String DUTY_PREFIX = "duty:";

    /** A duty of the document: the paragraphs it cites and its duty type (database spelling, may be null). */
    public record Duty(String para, String dutyType) {}

    public static List<ThemeRef> of(String documentCode, String documentTitle, String penaltyPara, List<Duty> duties) {
        List<ThemeRef> out = new ArrayList<>();
        if (documentCode == null) return out;
        out.add(new ThemeRef(DOCUMENT_PREFIX + documentCode, documentTitle));
        if (penaltyPara == null || penaltyPara.isBlank()) return out;
        PenalisedTheme cited = new PenalisedTheme().penalty(penaltyPara);
        new TreeSet<>(duties.stream().filter(d -> d.dutyType() != null && cited.covers(d.para())).map(Duty::dutyType).toList())
                .forEach(t -> out.add(new ThemeRef(DUTY_PREFIX + t, DutyLabels.dutyType(t))));
        return out;
    }
}
