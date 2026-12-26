package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.document.Document;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ObligationRepository extends JpaRepository<Obligation, Long> {
    List<Obligation> findAllByOrderBySortOrder();
    List<Obligation> findByDocumentOrderBySortOrder(Document document);
    List<Obligation> findByDocumentAndSourceOrderBySortOrder(Document document, String source);
    Optional<Obligation> findByCode(String code);
    List<Obligation> findByCodeIn(java.util.Collection<String> codes);
    Page<Obligation> findByReviewStateAndRetiredAtIsNull(ReviewState state, Pageable page);
}
