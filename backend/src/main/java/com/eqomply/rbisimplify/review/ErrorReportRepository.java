package com.eqomply.rbisimplify.review;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ErrorReportRepository extends JpaRepository<ErrorReport, Long> {
    Page<ErrorReport> findByStatusInOrderByCreatedAtDescIdDesc(Collection<String> statuses, Pageable page);
    Page<ErrorReport> findByStatusInAndTypeOrderByCreatedAtDescIdDesc(Collection<String> statuses, String type, Pageable page);
    List<ErrorReport> findByObligationCodeOrderByCreatedAtDescIdDesc(String code);
    Optional<ErrorReport> findByToken(String token);

    /** [status, reports] for every status that has reports. */
    @Query("select r.status, count(r) from ErrorReport r group by r.status")
    List<Object[]> countByStatus();

    /** Per obligation code: [code, open reports (received or being checked), all reports]. */
    @Query("select r.obligationCode, sum(case when r.status in ('received', 'being_checked') then 1 else 0 end), count(r) from ErrorReport r "
            + "where r.obligationCode in :codes group by r.obligationCode")
    List<Object[]> countsFor(Collection<String> codes);
}
