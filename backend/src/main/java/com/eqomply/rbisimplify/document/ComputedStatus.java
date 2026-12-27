package com.eqomply.rbisimplify.document;

import java.time.LocalDate;

/** A document's status on one day, with the date its label carries, if any. */
public record ComputedStatus(DocumentStatus kind, LocalDate on) {
    public String label() { return kind.label(on); }

    public boolean live() { return kind.live(); }
}
