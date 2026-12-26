package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.document.Document;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Set;

public interface ObligationChangeRepository extends JpaRepository<ObligationChange, Long> {
    @Query("select c from ObligationChange c join fetch c.obligation where c.document = :document order by c.changedAt desc, c.id desc")
    List<ObligationChange> findByDocumentNewestFirst(Document document);

    /** Ids of the obligations that already have a change of this kind attributed to the document. */
    @Query("select c.obligation.id from ObligationChange c where c.document = :document and c.kind = :kind")
    Set<Long> obligationIdsWith(Document document, ObligationChange.Kind kind);
}
