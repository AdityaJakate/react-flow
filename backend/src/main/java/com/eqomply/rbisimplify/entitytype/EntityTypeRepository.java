package com.eqomply.rbisimplify.entitytype;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EntityTypeRepository extends JpaRepository<EntityType, Long> {
    Optional<EntityType> findByCode(String code);

    /**
     * The one message for an entity type code we don't have, the API's 400. Throw it outside the repository (from
     * {@code findByCode(code).orElseThrow(...)}): thrown inside a repository method, Spring would translate it.
     */
    static IllegalArgumentException unknownCode(String code) {
        return new IllegalArgumentException("No entity type has the code " + code + ".");
    }
    List<EntityType> findAllByOrderBySortOrderAsc();
}
