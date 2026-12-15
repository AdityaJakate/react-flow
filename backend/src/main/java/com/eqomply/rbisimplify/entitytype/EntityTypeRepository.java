package com.eqomply.rbisimplify.entitytype;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EntityTypeRepository extends JpaRepository<EntityType, Long> {
    Optional<EntityType> findByCode(String code);
    List<EntityType> findAllByOrderBySortOrderAsc();
}
