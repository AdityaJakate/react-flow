package com.eqomply.rbisimplify.faq;

/**
 * A link RBI put inside a question or an answer: characters {@code start} to {@code end} of that field ("question" or
 * "answer"), pointing at {@code url}. Stored in faq_item.citations.
 */
public record FaqCitation(String field, int start, int end, String url) {
    public static final String QUESTION = "question";
    public static final String ANSWER = "answer";
}
