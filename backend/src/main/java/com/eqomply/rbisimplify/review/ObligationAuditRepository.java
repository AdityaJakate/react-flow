package com.eqomply.rbisimplify.review;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;

public interface ObligationAuditRepository extends JpaRepository<ObligationAudit, Long> {
    Page<ObligationAudit> findByStatusAndAcceptedByNotOrderBySampledAtAscIdAsc(String status, String acceptedBy, Pageable page);
    long countByStatusAndAcceptedBy(String status, String acceptedBy);
    long countByStatus(String status);

    /** The audit, locked for the rest of the transaction, so two editors can't both decide it. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from ObligationAudit a where a.id = :id")
    java.util.Optional<ObligationAudit> lockById(@org.springframework.data.repository.query.Param("id") long id);
    List<ObligationAudit> findByObligationCodeAndStatus(String code, String status);
    List<ObligationAudit> findByBatchIdAndStatus(String batchId, String status);

    /** Per duty type: [type, audited, failed] over audits finished since {@code since} (all time when null is not wanted: pass a far past). */
    @Query("select coalesce(a.dutyType, 'unsorted'), count(a), sum(case when a.status = 'failed' then 1 else 0 end) from ObligationAudit a "
            + "where a.status in ('passed', 'failed') and a.auditedAt >= :since group by coalesce(a.dutyType, 'unsorted')")
    List<Object[]> doneByType(Instant since);

    /** Batch lines audited since: [audited, failed]. */
    @Query("select count(a), coalesce(sum(case when a.status = 'failed' then 1 else 0 end), 0) from ObligationAudit a "
            + "where a.sampleKind = 'batch' and a.status in ('passed', 'failed') and a.auditedAt >= :since")
    List<Object[]> batchDoneSince(Instant since);
}
