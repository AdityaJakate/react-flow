package com.eqomply.rbisimplify.export;

import com.eqomply.rbisimplify.common.IndependenceLine;
import com.eqomply.rbisimplify.document.Dtos.SiteChangeView;
import com.eqomply.rbisimplify.document.Dtos.SuccessorView;
import com.eqomply.rbisimplify.obligation.SourceTag;
import com.eqomply.rbisimplify.obligation.SourceTagText;
import com.eqomply.rbisimplify.successor.SuccessorLines;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * The register's changes as spreadsheet rows: a line on what was left out, the header, one row per change with the
 * duty's label and, for a retired duty, where it went ("Replaced by"), then the independence and export lines. AI
 * drafts are left out as in the register CSV. Pure.
 */
public final class ChangesCsv {
    private ChangesCsv() {}

    public static final List<String> HEADER = List.of("Obligation ID", "Duty", "Change", "Effective from", "Changed on", "Document", "Label",
            "Replaced by");

    /**
     * @param tags        each changed duty's source tag now, by code (a duty with none is left out: it no longer exists)
     * @param successors  where retired duties went, by code
     */
    public static List<List<String>> rows(List<SiteChangeView> changes, Map<String, SourceTag> tags, Map<String, SuccessorView> successors,
                                          LocalDate since, LocalDate textReadOn, String exportLine, ZoneId zone) {
        List<List<String>> body = new ArrayList<>();
        int leftOut = 0;
        for (SiteChangeView c : changes) {
            SourceTag tag = tags.get(c.obligationCode());
            if (tag == null) continue;
            if (!ExportGate.inRegisterFile(tag.kind().name())) { leftOut++; continue; }
            boolean retired = "retired".equals(c.kind());
            body.add(Arrays.asList(c.obligationCode(), c.obligationTitle(), c.kind(), Objects.toString(c.effectiveFrom(), ""),
                    LocalDate.ofInstant(c.changedAt(), zone).toString(), c.documentTitle(), SourceTagText.of(tag, zone),
                    retired ? SuccessorLines.replacedBy(successors.get(c.obligationCode())) : ""));
        }
        List<List<String>> out = new ArrayList<>();
        out.add(List.of(ExportGate.leftOutLine(leftOut, 0)));
        out.add(HEADER);
        out.addAll(body);
        out.add(List.of());
        out.add(List.of("Changes to the register since " + com.eqomply.rbisimplify.obligation.DueText.date(since) + ", newest first."));
        out.add(List.of(IndependenceLine.text(textReadOn)));
        out.add(List.of(exportLine));
        return out;
    }
}
