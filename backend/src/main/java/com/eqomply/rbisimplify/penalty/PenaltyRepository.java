package com.eqomply.rbisimplify.penalty;

import com.eqomply.rbisimplify.document.Document;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PenaltyRepository extends JpaRepository<Penalty, Long> {
    List<Penalty> findAllByOrderByOrderDateDesc();
    List<Penalty> findByDocumentOrderByOrderDateDesc(Document document);
}
