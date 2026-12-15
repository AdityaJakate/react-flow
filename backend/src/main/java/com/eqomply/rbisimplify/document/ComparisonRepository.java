package com.eqomply.rbisimplify.document;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ComparisonRepository extends JpaRepository<Comparison, Long> {
    Optional<Comparison> findByDocument(Document document);
}
