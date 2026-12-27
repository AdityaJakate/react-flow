package com.eqomply.rbisimplify.faq;

import java.time.LocalDate;
import java.util.List;

/** An RBI FAQ page as read: its title and printed date (either may be null when the page shows none) and its questions. */
public record FaqPage(String externalId, String url, String title, LocalDate issuedOn, String pdfUrl, List<ParsedFaqItem> items) {}
