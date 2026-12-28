package com.eqomply.rbisimplify.export;

import com.eqomply.rbisimplify.common.IndependenceLine;
import com.eqomply.rbisimplify.document.DtoMapper;
import com.eqomply.rbisimplify.document.Dtos.DocumentSummary;
import com.eqomply.rbisimplify.document.Dtos.ObligationView;
import com.eqomply.rbisimplify.obligation.DueRule;
import com.eqomply.rbisimplify.obligation.DueText;
import com.eqomply.rbisimplify.obligation.DutyLabels;
import com.eqomply.rbisimplify.obligation.SourceTagText;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * The register as spreadsheet rows: a line on what was left out and why, the column header, one row per duty with its
 * label ("AI draft · not checked", "Passed automatic checks · not read by a person", "Checked by an editor · ..."), then
 * the independence, gate and export lines. Pure.
 */
public final class RegisterCsv {
    private RegisterCsv() {}

    public static final List<String> HEADER = List.of("Obligation ID", "Duty", "Plain words", "Duty type", "Who", "Due", "Due date",
            "Frequency", "Effective from", "Document", "Ref no", "Para", "Document status", "Label", "RBI link");

    public static List<List<String>> rows(RegisterSnapshot s, ZoneId zone) {
        List<List<String>> out = new ArrayList<>();
        out.add(List.of(s.leftOutLine()));
        out.add(HEADER);
        record Dated(ObligationView o, DueRule rule, LocalDate on) {}
        List<Dated> dated = s.obligations().stream().map(o -> {
            DueRule r = DtoMapper.dueRuleOf(o);
            return new Dated(o, r, DueText.dueDateOf(r, s.today()));
        }).sorted(Comparator.comparing(Dated::on, Comparator.nullsLast(Comparator.naturalOrder()))).toList();
        for (Dated d : dated) out.add(row(d.o(), d.rule(), d.on(), s, zone));
        out.add(List.of());
        out.add(List.of(IndependenceLine.text(s.textReadOn())));
        out.add(List.of(s.gate().line()));
        out.add(List.of(s.exportLine()));
        return out;
    }

    private static List<String> row(ObligationView o, DueRule rule, LocalDate dueOn, RegisterSnapshot s, ZoneId zone) {
        DocumentSummary doc = s.document(o.documentCode());
        LocalDate effective = rule != null && rule.effectiveFrom() != null ? rule.effectiveFrom() : doc == null ? null : doc.effectiveOn();
        return java.util.Arrays.asList(
                o.code(), o.title(), o.plain(), DutyLabels.dutyType(o.dutyType()), DutyLabels.functions(o.functions()),
                DueText.withReference(rule, s.today()), iso(dueOn),
                rule == null || rule.frequency() == null ? "" : DutyLabels.frequency(rule.frequency().dbValue()),
                iso(effective), o.documentTitle(), doc == null ? null : doc.refNo(), o.para(),
                doc == null ? null : doc.status(), SourceTagText.of(DtoMapper.tag(o.sourceTag()), zone),
                doc == null ? null : doc.sourceUrl());
    }

    private static String iso(LocalDate d) {
        return Objects.toString(d, "");
    }
}
