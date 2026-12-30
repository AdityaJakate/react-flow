package com.eqomply.rbisimplify.obligation;

import jakarta.persistence.*;

import java.time.Instant;

/** An AI duty an editor rejected, split or merged away, remembered by its fingerprint ({@link RejectionMemory}). */
@Entity
@Table(name = "obligation_rejection")
public class ObligationRejection {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(name = "document_id") public Long documentId;
    @Column(name = "obligation_code") public String obligationCode;
    /** reject, split or merge. */
    public String verdict;
    @Column(name = "para_keys") public String paraKeys;
    @Column(name = "title_tokens") public String titleTokens;
    @Column(name = "title_sha") public String titleSha;
    public String actor;
    public Instant at;
    /** Set when the editor took the reject back: then it is no longer remembered. */
    @Column(name = "withdrawn_at") public Instant withdrawnAt;

    public RejectionMemory.Fingerprint fingerprint() { return new RejectionMemory.Fingerprint(paraKeys, titleTokens, titleSha); }
}
