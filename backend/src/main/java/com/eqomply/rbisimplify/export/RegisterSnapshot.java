package com.eqomply.rbisimplify.export;

import com.eqomply.rbisimplify.document.Dtos.DocumentSummary;
import com.eqomply.rbisimplify.document.Dtos.ObligationView;
import com.eqomply.rbisimplify.document.Dtos.TakesEffectEvent;
import com.eqomply.rbisimplify.obligation.DueText;
import com.eqomply.rbisimplify.obligation.GateState;
import com.eqomply.rbisimplify.obligation.SourceTag;
import com.eqomply.rbisimplify.obligation.SourceTagText;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Everything one export writes, read once: the register's duties for the CSV (AI drafts already left out unless asked
 * for), every duty for the calendar's own rule ({@link ExportGate#inCalendar}), their documents by code, the dated
 * events, and the lines about the export itself.
 *
 * @param entityTypeName        whose register this is; null for every entity type
 * @param eventTags             the source tag of each duty that only says when rules take effect and may reach the calendar, by code
 * @param textReadOn            when RBI's text was last read; null when never
 * @param allObligations        every duty in the register, AI drafts included, before any export rule
 * @param eventsLeftOutAi       "takes effect" duties left out of the calendar as AI drafts
 * @param eventsLeftOutHighRisk "takes effect" duties left out of the calendar as high-risk lines no editor has checked
 */
public record RegisterSnapshot(List<ObligationView> obligations, Map<String, DocumentSummary> documents,
                               List<TakesEffectEvent> events, Map<String, SourceTag> eventTags, String entityTypeName,
                               boolean includeUncheckedAi, LocalDate today, LocalDate textReadOn, GateState gate,
                               List<ObligationView> allObligations, int eventsLeftOutAi, int eventsLeftOutHighRisk) {

    /** A snapshot whose duties are all there is: nothing was left out before it. */
    public RegisterSnapshot(List<ObligationView> obligations, Map<String, DocumentSummary> documents,
                            List<TakesEffectEvent> events, Map<String, SourceTag> eventTags, String entityTypeName,
                            boolean includeUncheckedAi, LocalDate today, LocalDate textReadOn, GateState gate) {
        this(obligations, documents, events, eventTags, entityTypeName, includeUncheckedAi, today, textReadOn, gate, obligations, 0, 0);
    }

    public DocumentSummary document(String code) {
        return documents.get(code);
    }

    /** How many AI drafts the CSV leaves out. */
    public int aiDraftsLeftOut() {
        return (int) allObligations.stream().filter(o -> ExportGate.aiDraft(o.sourceTag().kind())).count()
                - (int) obligations.stream().filter(o -> ExportGate.aiDraft(o.sourceTag().kind())).count();
    }

    /** The CSV's first line: how many lines were left out and why. */
    public String leftOutLine() {
        return ExportGate.leftOutLine(aiDraftsLeftOut(), 0);
    }

    /** "Exported on 26 Dec 2026 for NBFC. AI drafts are left out." */
    public String exportLine() {
        String whose = entityTypeName == null ? "for all entity types" : "for " + entityTypeName;
        String ai = includeUncheckedAi ? "AI drafts are included and marked \"" + SourceTagText.AI_UNCHECKED + "\"."
                : "AI drafts are left out.";
        return "Exported on " + DueText.date(today) + " " + whose + ". " + ai;
    }
}
