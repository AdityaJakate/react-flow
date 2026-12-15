package com.eqomply.rbisimplify.document;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SourceListingRepository extends JpaRepository<SourceListing, Long> {
    List<SourceListing> findAllByOrderBySortOrderAsc();
}
