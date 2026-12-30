package com.eqomply.rbisimplify.review;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface ReportContactRepository extends JpaRepository<ReportContact, Long> {
    List<ReportContact> findByReportIdIn(Collection<Long> ids);

    /** Deletes the contacts whose day has come; returns how many. */
    @Modifying
    @Query("delete from ReportContact c where c.deleteAfter is not null and c.deleteAfter <= :today")
    int deleteDue(LocalDate today);
}
