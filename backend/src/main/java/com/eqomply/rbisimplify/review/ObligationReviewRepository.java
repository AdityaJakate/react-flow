package com.eqomply.rbisimplify.review;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ObligationReviewRepository extends JpaRepository<ObligationReview, Long> {
    List<ObligationReview> findByObligationCodeOrderByAtDescIdDesc(String code);
    Optional<ObligationReview> findFirstByObligationCodeOrderByAtDescIdDesc(String code);
    List<ObligationReview> findByBatchIdOrderByIdAsc(String batchId);
}
