package com.eqomply.rbisimplify.document;

import java.time.LocalDate;
import java.util.*;

/** Computes a document's status from its dates. Pure: same facts and day, same answer. */
public final class DocumentStatusCalculator {
    private DocumentStatusCalculator() {}

    static final String AMENDMENT = "Amendment";

    /** An amendment link: {@code from} changes {@code to}. */
    public record ChangeLink(long from, long to) {}

    /** First rule that matches wins. */
    public static ComputedStatus compute(DocumentFacts f, LocalDate today) {
        if (f.endKind() != null && (f.endedOn() == null || !f.endedOn().isAfter(today)))
            return new ComputedStatus(DocumentStatus.of(f.endKind()), null);
        if ("Draft".equals(f.docType())) return new ComputedStatus(DocumentStatus.DRAFT, null);
        if (f.effectiveOn() != null && f.effectiveOn().isAfter(today))
            return new ComputedStatus(DocumentStatus.IN_FORCE_FROM, f.effectiveOn());
        if (f.hasFutureParagraphs()) return new ComputedStatus(DocumentStatus.PARTLY_IN_FORCE, null);
        if (f.amendedOn() != null) return new ComputedStatus(DocumentStatus.AMENDED, f.amendedOn());
        if (f.effectiveOn() != null) return new ComputedStatus(DocumentStatus.IN_FORCE, null);
        return new ComputedStatus(DocumentStatus.ISSUED, null);
    }

    /**
     * Statuses of many documents at once. A document is amended when an amendment that changes it is itself in force.
     */
    public static Map<Long, ComputedStatus> computeAll(Map<Long, DocumentFacts> facts, Collection<ChangeLink> changes, LocalDate today) {
        Map<Long, LocalDate> amendedOn = new HashMap<>();
        for (ChangeLink l : changes) {
            DocumentFacts amendment = facts.get(l.from());
            if (amendment == null || !AMENDMENT.equals(amendment.docType()) || !facts.containsKey(l.to())) continue;
            if (amendment.effectiveOn() == null || !inForce(compute(amendment, today))) continue;
            amendedOn.merge(l.to(), amendment.effectiveOn(), DocumentStatusCalculator::later);
        }
        Map<Long, ComputedStatus> out = new HashMap<>();
        facts.forEach((id, f) -> out.put(id, compute(f.withAmendedOn(amendedOn.get(id)), today)));
        return out;
    }

    private static boolean inForce(ComputedStatus s) {
        return s.kind() == DocumentStatus.IN_FORCE || s.kind() == DocumentStatus.AMENDED
                || s.kind() == DocumentStatus.PARTLY_IN_FORCE;
    }

    private static LocalDate later(LocalDate a, LocalDate b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.isAfter(b) ? a : b;
    }
}
