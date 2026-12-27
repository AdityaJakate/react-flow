package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.document.Document;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ObligationRepository extends JpaRepository<Obligation, Long> {
    List<Obligation> findAllByOrderBySortOrder();
    List<Obligation> findByDocumentOrderBySortOrder(Document document);
    List<Obligation> findByDocumentAndSourceOrderBySortOrder(Document document, String source);
    Optional<Obligation> findByCode(String code);
    List<Obligation> findByCodeIn(java.util.Collection<String> codes);

    /** What a reader's report shows of its duty, in one query: [code, title, document code, short title, title, review state]. */
    @Query("select o.code, o.title, d.code, d.shortTitle, d.title, o.reviewState from Obligation o join o.document d where o.code in :codes")
    List<Object[]> reportHeadings(java.util.Collection<String> codes);
    Page<Obligation> findByReviewStateAndRetiredAtIsNull(ReviewState state, Pageable page);
}
