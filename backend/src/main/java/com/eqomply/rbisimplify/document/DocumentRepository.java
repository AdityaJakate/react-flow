package com.eqomply.rbisimplify.document;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface DocumentRepository extends JpaRepository<Document, Long> {
    Optional<Document> findByCode(String code);
    boolean existsByCode(String code);
    Optional<Document> findByRegulatorAndExternalId(com.eqomply.rbisimplify.regulator.Regulator regulator, String externalId);
    List<Document> findByPublishedTrueOrderByIssuedOnDesc();

    /** RBI documents whose full text has not been read yet, newest first; ones that failed last time come after. */
    @org.springframework.data.jpa.repository.Query("select d.id from Document d where d.regulator.code = 'RBI' and d.externalId is not null and (d.textStatus is null or d.textStatus = 'Failed') order by case when d.textStatus is null then 0 else 1 end, d.issuedOn desc nulls last, d.id")
    List<Long> findIdsWithoutText(org.springframework.data.domain.Pageable page);

    /** Documents with full text from RBI that the AI hasn't simplified yet, newest first; ones that failed come after. */
    @org.springframework.data.jpa.repository.Query("select d.id from Document d where d.textStatus = 'Loaded' and (d.aiStatus is null or d.aiStatus = 'Failed') order by case when d.aiStatus is null then 0 else 1 end, d.issuedOn desc nulls last, d.id")
    List<Long> findIdsToSimplify(org.springframework.data.domain.Pageable page);

    @org.springframework.data.jpa.repository.Query(value = "select max(external_id::bigint) from document where regulator_id = :regulatorId and external_id ~ '^[0-9]+$'", nativeQuery = true)
    Long maxNumericExternalId(@org.springframework.data.repository.query.Param("regulatorId") Long regulatorId);

    long countByTextStatus(String textStatus);
    List<Document> findAllByOrderByIssuedOnDesc();
}
