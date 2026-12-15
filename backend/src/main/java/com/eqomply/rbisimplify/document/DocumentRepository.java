package com.eqomply.rbisimplify.document;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface DocumentRepository extends JpaRepository<Document, Long> {
    Optional<Document> findByCode(String code);
    List<Document> findByPublishedTrueOrderByIssuedOnDesc();
    List<Document> findAllByOrderByIssuedOnDesc();
}
