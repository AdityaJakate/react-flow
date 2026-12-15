package com.eqomply.rbisimplify.ingest;

import com.eqomply.rbisimplify.document.Document;
import jakarta.persistence.*;
import java.time.Instant;

/** A new item seen on a regulator's feed, waiting for an editor to add it as a document or ignore it. */
@Entity
@Table(name = "inbox_item")
public class InboxItem {
    public enum Status { NEW, ADDED, IGNORED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "feed_id") public FeedSource feed;
    public String guid;
    public String title;
    public String link;
    @Column(name = "published_at") public Instant publishedAt;
    @Column(name = "fetched_at") public Instant fetchedAt = Instant.now();
    @Enumerated(EnumType.STRING) public Status status = Status.NEW;
    @ManyToOne @JoinColumn(name = "document_id") public Document document;
}
