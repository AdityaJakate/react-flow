package com.eqomply.rbisimplify.ingest;

import com.eqomply.rbisimplify.regulator.Regulator;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "feed_source")
public class FeedSource {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "regulator_id") public Regulator regulator;
    public String name;
    public String url;
    public boolean enabled = true;
    @Column(name = "last_run_at") public Instant lastRunAt;
    @Column(name = "last_error") public String lastError;
}
