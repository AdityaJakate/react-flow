package com.eqomply.rbisimplify.obligation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ObligationRejectionRepository extends JpaRepository<ObligationRejection, Long> {
    List<ObligationRejection> findByDocumentIdAndWithdrawnAtIsNull(long documentId);
    List<ObligationRejection> findByObligationCodeAndWithdrawnAtIsNull(String code);
}
