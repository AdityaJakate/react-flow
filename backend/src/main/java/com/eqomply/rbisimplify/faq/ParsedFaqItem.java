package com.eqomply.rbisimplify.faq;

import java.util.List;

/**
 * One question of an RBI FAQ page as read: RBI's number as printed ("14", "Q12"; null when it prints none), the section
 * heading it sits under (null when none), and the question and answer in RBI's words (see {@link FaqPageParser}).
 */
public record ParsedFaqItem(String no, String section, String question, String answer, List<FaqCitation> citations) {}
