package com.eqomply.rbisimplify.faq;

import java.time.LocalDate;

/** One FAQ listed on RBI's FAQ index: its id, title and the date shown beside it, under its department's heading. */
public record FaqIndexEntry(String externalId, String title, LocalDate listedOn, String department) {}
