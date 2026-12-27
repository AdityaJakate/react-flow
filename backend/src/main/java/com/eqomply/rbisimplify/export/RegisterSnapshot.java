package com.eqomply.rbisimplify.export;

import com.eqomply.rbisimplify.document.Dtos.DocumentSummary;
import com.eqomply.rbisimplify.document.Dtos.ObligationView;
import com.eqomply.rbisimplify.document.Dtos.TakesEffectEvent;
import com.eqomply.rbisimplify.obligation.DueText;
import com.eqomply.rbisimplify.obligation.GateState;
import com.eqomply.rbisimplify.obligation.SourceTag;

import java.time.LocalDate;
import java.util.Map;
import java.util.List;

/**
 * Everything one export writes, read once: the register's duties (unchecked AI already left out when asked), their
 * documents by code, the dated events, and the lines about the export itself.
 *
 * @param entityTypeName  whose register this is; null for every entity type
 * @param eventTags       the source tag of each duty that only says when rules take effect, by code
 * @param textReadOn      when RBI's text was last read; null when never
 */
public record RegisterSnapshot(List<ObligationView> obligations, Map<String, DocumentSummary> documents,
                               List<TakesEffectEvent> events, Map<String, SourceTag> eventTags, String entityTypeName,
                               boolean includeUncheckedAi, LocalDate today, LocalDate textReadOn, GateState gate) {

    public DocumentSummary document(String code) {
        return documents.get(code);
    }

    /** "Exported on 26 Dec 2026 for NBFC. Unchecked AI duties are left out." */
    public String exportLine() {
        String whose = entityTypeName == null ? "for all entity types" : "for " + entityTypeName;
        String ai = includeUncheckedAi ? "Unchecked AI duties are included and marked \"AI, not checked\"."
                : "Unchecked AI duties are left out.";
        return "Exported on " + DueText.date(today) + " " + whose + ". " + ai;
    }
}
