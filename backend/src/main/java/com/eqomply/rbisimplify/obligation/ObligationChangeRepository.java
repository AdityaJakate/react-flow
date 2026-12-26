package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.document.Document;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ObligationChangeRepository extends JpaRepository<ObligationChange, Long> {
    @Query("select c from ObligationChange c join fetch c.obligation where c.document = :document order by c.changedAt desc, c.id desc")
    List<ObligationChange> findByDocumentNewestFirst(Document document);

    boolean existsByObligationAndDocumentAndKind(Obligation obligation, Document document, ObligationChange.Kind kind);
}
