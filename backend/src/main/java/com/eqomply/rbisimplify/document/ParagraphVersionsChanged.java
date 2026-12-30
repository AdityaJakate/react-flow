package com.eqomply.rbisimplify.document;

import java.time.LocalDate;
import java.util.List;

/**
 * The current text of some of a document's paragraphs changed: a new reading of RBI's page showed other words, or an
 * amendment took effect. Published after the change commits, outside any transaction, so a listener reads the new text
 * (use {@code @EventListener}; a {@code @TransactionalEventListener} needs {@code fallbackExecution = true}). Not
 * published when a version is only recorded for a later day: the daily job publishes it on the day it takes effect.
 *
 * @param cause "import" or "amendment:&lt;code&gt;"
 */
public record ParagraphVersionsChanged(long documentId, String documentCode, String cause, List<Change> changes) {
    public ParagraphVersionsChanged {
        changes = List.copyOf(changes);
    }

    /** One paragraph: its version address, its number, what happened (changed, inserted, deleted) and from which day. */
    public record Change(String address, String no, String kind, LocalDate on) {
        public static final String CHANGED = "changed", INSERTED = "inserted", DELETED = "deleted";
    }

    /** The version addresses of the paragraphs that changed. */
    public List<String> addresses() {
        return changes.stream().map(Change::address).toList();
    }
}
