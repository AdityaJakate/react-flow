package com.eqomply.rbisimplify.faq;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** The JSON of RBI's FAQs in GET /api/documents/{code} and GET /api/faqs (see /home/claude/work/pr5b-api-shapes.md). */
public final class FaqDtos {
    private FaqDtos() {}

    public record FaqPageRef(String externalId, String title, String url, LocalDate issuedOn, LocalDate readOn) {}

    public record FaqLinkView(String kind, String label, String matchedOn) {}

    /** A question tied to a document: RBI's words, its page, and how it is tied. */
    public record LinkedFaq(long id, String no, String section, String question, String answer, FaqPageRef faq, FaqLinkView link) {}

    /** byParagraph: keyed by our paragraph number; document: links to the document as a whole. */
    public record DocumentFaqs(Map<String, List<LinkedFaq>> byParagraph, List<LinkedFaq> document) {
        public static final DocumentFaqs NONE = new DocumentFaqs(Map.of(), List.of());
    }

    public record FaqDocumentLink(String documentCode, String documentTitle, String para, String kind, String label) {}

    public record FaqSearchItem(long id, String no, String section, String question, String answer, FaqPageRef faq,
                                String snippet, List<FaqDocumentLink> links) {}

    public record FaqPageSummary(String externalId, String title, String url, LocalDate issuedOn, LocalDate readOn, int items) {}

    public record FaqSearchResult(String q, int total, int limit, List<FaqSearchItem> items, List<FaqPageSummary> pages) {}
}
