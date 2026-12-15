package com.eqomply.rbisimplify.ingest;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface InboxItemRepository extends JpaRepository<InboxItem, Long> {
    boolean existsByGuid(String guid);
    List<InboxItem> findByStatusOrderByPublishedAtDesc(InboxItem.Status status);
    List<InboxItem> findTop200ByOrderByPublishedAtDesc();
}
