package com.eqomply.rbisimplify.obligation;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * The memory of AI duties an editor took out ({@link RejectionMemory}): written when an editor rejects, splits or
 * merges one, read by every AI reading of its document, withdrawn when a reject is taken back. Callers run inside their
 * own transaction.
 */
@Service
public class ObligationRejections {
    private final ObligationRejectionRepository rows;

    public ObligationRejections(ObligationRejectionRepository rows) { this.rows = rows; }

    /** Remembers an AI duty by the AI's own title and citation; editor duties are never read back by the AI, so they aren't. */
    public void remember(Obligation o, String verdict, String actor, Instant at) {
        if (!Obligation.SOURCE_AI.equals(o.source)) return;
        RejectionMemory.Fingerprint f = RejectionMemory.Fingerprint.of(o.aiPara != null ? o.aiPara : o.para,
                o.aiTitle != null ? o.aiTitle : o.title);
        ObligationRejection r = new ObligationRejection();
        r.documentId = o.document.id; r.obligationCode = o.code; r.verdict = verdict;
        r.paraKeys = f.paraKeys(); r.titleTokens = f.titleTokens(); r.titleSha = f.titleSha(); r.actor = actor; r.at = at;
        rows.save(r);
    }

    public void withdraw(String code, Instant at) {
        for (ObligationRejection r : rows.findByObligationCodeAndWithdrawnAtIsNull(code)) r.withdrawnAt = at;
    }

    public List<RejectionMemory.Fingerprint> forDocument(long documentId) {
        return rows.findByDocumentIdAndWithdrawnAtIsNull(documentId).stream().map(ObligationRejection::fingerprint).toList();
    }
}
