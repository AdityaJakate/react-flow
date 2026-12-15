package com.eqomply.rbisimplify.document;

import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Read models returned by the public API. */
public final class Dtos {
    private Dtos() {}

    public record Deadline(LocalDate on, String what) {}

    public record DocumentSummary(String code, String type, String title, String shortTitle, String refNo, LocalDate issuedOn,
                                  String effective, String status, String addressee, String line, String sourceUrl,
                                  String action, Deadline deadline, boolean applies, String reason,
                                  String source, String sourceListUrl) {}

    public record ObligationView(String code, String documentCode, String documentTitle, String para, String title, String plain,
                                 String quote, List<String> steps, String priority, LocalDate dueOn, String source) {}

    /** A consequence of not complying, as the document's own text states it, read by AI. */
    public record PenaltyNote(String text, List<String> paras) {}

    public record PenaltyView(String code, LocalDate orderDate, LocalDate pressDate, String pressUrl, String entityName,
                              BigDecimal amountLakh, String finding, String documentCode, String documentTitle, String para,
                              String ruleNote, List<String> steps) {}

    public record View(String entityType, String entityTypeName, boolean loaded, List<DocumentSummary> documents,
                       List<ObligationView> obligations, List<PenaltyView> penalties) {}

    public record VersionView(String label, String dated, String note, boolean current) {}

    public record ParagraphView(String no, String heading, String text, String plain, String note, JsonNode history,
                                List<String> refs, String changeLabel) {}

    public record ChapterView(String code, String name, String ruleLabel, List<ParagraphView> paragraphs) {}

    public record LinkView(String relation, String direction, String code, String type, String title, LocalDate issuedOn, String status) {}

    public record ComparisonRowView(String para, String kind, String oldText, String newText, String note) {}

    public record ComparisonView(String oldLabel, String newLabel, String line, List<ComparisonRowView> rows) {}

    public record DocumentDetail(DocumentSummary document, String preamble, List<String> summary, String summaryKind, List<String> todos,
                                 List<VersionView> versions, List<ChapterView> chapters, List<LinkView> links,
                                 ComparisonView comparison, List<ObligationView> obligations, List<PenaltyView> penalties,
                                 String whatChanged, List<PenaltyNote> penaltyNotes, String aiModel) {}

    public record SearchHit(String documentCode, String documentTitle, String para, String heading, String snippet, double rank) {}
}
