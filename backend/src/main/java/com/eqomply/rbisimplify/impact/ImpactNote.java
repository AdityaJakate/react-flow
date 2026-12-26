package com.eqomply.rbisimplify.impact;

import com.eqomply.rbisimplify.document.Dtos.*;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A one-page draft on what a notification or amendment changes for a reader: what it amends, from when, whether it
 * applies to them, the text changes, the obligations it added, changed or retired, and our reading of Board approval
 * and reporting. {@code applies}: yes, partly or no; null without a profile.
 */
public record ImpactNote(DocumentSummary document, String department, String departmentCode, List<AmendedDocument> amends,
                         EffectiveDates effectiveDates, String applies, List<MatchReason> matchReasons,
                         List<ProfileAnswer> answersUsed, TextChanges textChanges, ObligationChanges obligations,
                         ImpactSignal boardApproval, ImpactSignal reportingToRbi, boolean aiParts, List<String> summary,
                         String summaryKind, String whatChanged, LocalDate generatedOn, LocalDate textReadOn, String disclaimer) {

    public static final String DISCLAIMER = "Draft, not a compliance determination.";

    /** {@code relation}: Changes, Repeals or Updates. {@code paragraphs}: comparison row labels, verbatim. */
    public record AmendedDocument(DocRef document, String type, String status, String statusKind, String relation,
                                  List<String> paragraphs) {}

    public record ParagraphDate(String para, LocalDate from) {}

    public record EffectiveDates(String effective, LocalDate effectiveOn, LocalDate endedOn, List<ParagraphDate> paragraphs,
                                 List<TakesEffectEvent> takesEffect) {}

    /** {@code reason} is set when there is nothing to compare. */
    public record TextChanges(List<ComparedText> comparisons, String reason) {}

    public record ComparedText(DocRef document, String oldLabel, String newLabel, String line, SourceTagView sourceTag,
                               List<TextChangeRow> rows) {}

    /** {@code attributed} is false when several documents change the compared text and this row can't be tied to one. */
    public record TextChangeRow(String para, String kind, String oldText, String newText, String note, boolean attributed) {}

    public record ObligationChanges(List<ImpactObligation> added, List<ImpactObligation> changed, List<ImpactObligation> retired) {}

    /** {@code appliesToYou}: the obligation's own rule against the profile, null without one. */
    public record ImpactObligation(ObligationView obligation, Boolean appliesToYou, Instant changedAt, LocalDate effectiveFrom,
                                   JsonNode fields) {}

    /** {@code tag} is always OUR_MAPPING: our reading, not RBI's. */
    public record ImpactSignal(boolean found, SourceTagView tag, List<SignalBasis> basis) {}

    public record SignalBasis(String code, String title, String para, SourceTagView sourceTag, String matched) {}
}
