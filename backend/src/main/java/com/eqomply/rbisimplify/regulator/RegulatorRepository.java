package com.eqomply.rbisimplify.regulator;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface RegulatorRepository extends JpaRepository<Regulator, Long> {
    Optional<Regulator> findByCode(String code);
}
