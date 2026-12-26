package com.eqomply.rbisimplify.document;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

/** When RBI's own text was last read, as a day in India: for one document, or the latest over the site. */
@Component
public class TextReadDates {
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public TextReadDates(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc; this.clock = clock;
    }

    /** Null when the document's text was never read from RBI. */
    public LocalDate of(Document d) {
        return day(d.textFetchedAt);
    }

    /** The latest read over published documents; null when none was read. */
    public LocalDate latest() {
        Timestamp t = jdbc.queryForObject("select max(text_fetched_at) from document where published", Timestamp.class);
        return t == null ? null : day(t.toInstant());
    }

    private LocalDate day(Instant at) {
        return at == null ? null : LocalDate.ofInstant(at, clock.getZone());
    }
}
