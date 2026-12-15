package com.eqomply.rbisimplify.document;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DocumentLinkRepository extends JpaRepository<DocumentLink, Long> {
    List<DocumentLink> findByFromOrderBySortOrder(Document from);
    List<DocumentLink> findByTo(Document to);
    boolean existsByFromAndTo(Document from, Document to);
}
