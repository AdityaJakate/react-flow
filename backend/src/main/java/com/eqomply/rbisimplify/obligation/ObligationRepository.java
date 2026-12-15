package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.document.Document;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ObligationRepository extends JpaRepository<Obligation, Long> {
    List<Obligation> findAllByOrderBySortOrder();
    List<Obligation> findByDocumentOrderBySortOrder(Document document);
    void deleteByDocumentAndSource(Document document, String source);
}
