package com.eqomply.rbisimplify.entitytype;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Keeps each entity type's {@link Coverage} true to the documents loaded. The rule lives in one SQL function
 * (migration V39); this runs it at start-up, after the seed pack and the trust backfill.
 */
@Service
@Order(30)
public class CoverageService implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(CoverageService.class);

    private final JdbcTemplate jdbc;

    public CoverageService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public void run(ApplicationArguments args) {
        int changed = refresh();
        if (changed > 0) log.info("Coverage changed for {} entity types", changed);
    }

    /** Recomputes every entity type's coverage; returns how many changed. */
    public int refresh() {
        Integer changed = jdbc.queryForObject("select refresh_entity_type_coverage()", Integer.class);
        return changed == null ? 0 : changed;
    }
}
