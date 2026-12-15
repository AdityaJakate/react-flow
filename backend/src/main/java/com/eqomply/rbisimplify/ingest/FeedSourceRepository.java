package com.eqomply.rbisimplify.ingest;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface FeedSourceRepository extends JpaRepository<FeedSource, Long> {
    Optional<FeedSource> findByUrl(String url);
    List<FeedSource> findByEnabledTrue();
}
