package com.eqomply.rbisimplify.review;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface ErrorReportRepository extends JpaRepository<ErrorReport, Long> {
    Page<ErrorReport> findByStatusOrderByCreatedAtDescIdDesc(String status, Pageable page);
    List<ErrorReport> findByObligationCodeOrderByCreatedAtDescIdDesc(String code);

    /** Per obligation code: [code, reports with status new, all reports]. */
    @Query("select r.obligationCode, sum(case when r.status = 'new' then 1 else 0 end), count(r) from ErrorReport r "
            + "where r.obligationCode in :codes group by r.obligationCode")
    List<Object[]> countsFor(Collection<String> codes);
}
