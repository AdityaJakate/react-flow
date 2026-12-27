package com.eqomply.rbisimplify.activity;

import com.eqomply.rbisimplify.activity.ActivityDtos.ActivityRequest;
import com.eqomply.rbisimplify.entitytype.EntityTypeRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/**
 * V51 on a database that already has click totals: the old rows become "not picked" (''), and a click with no entity
 * type afterwards adds to the same row rather than starting a second one for the day.
 */
@Testcontainers(disabledWithoutDocker = true)
class ActivityEntityTypeMigrationTest {
    @Container
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final String TODAY = "(now() at time zone 'Asia/Kolkata')::date";

    @Test
    void oldTotalsCountAsNotPickedAndKeepAddingUp() {
        DriverManagerDataSource ds = new DriverManagerDataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword());
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        migrate(ds, "50");
        String code = jdbc.queryForObject("select code from document order by code limit 1", String.class);
        jdbc.update("insert into activity_count (day, document_code, action, detail, clicks, people) values (" + TODAY
                + ", ?, 'OPEN_DOCUMENT', '', 3, 2)", code);
        jdbc.update("insert into activity_count (day, document_code, action, detail, clicks, people) values (" + TODAY
                + ", ?, 'OPEN_TAB', 'summary', 4, 0)", code);
        jdbc.update("insert into activity_count (day, document_code, action, detail, clicks, people) values (" + TODAY
                + " - 3, ?, 'OPEN_DOCUMENT', '', 1, 1)", code);

        migrate(ds, "51");
        assertEquals(List.of(""), jdbc.queryForList("select distinct entity_type from activity_count", String.class));
        assertEquals(3, jdbc.queryForObject("select count(*) from activity_count", Integer.class));

        ActivityService service = new ActivityService(new NamedParameterJdbcTemplate(ds), mock(EntityTypeRepository.class));
        service.count(new ActivityRequest(ActivityAction.OPEN_DOCUMENT, code, null, true, null));
        service.count(new ActivityRequest(ActivityAction.OPEN_TAB, code, "summary", false));
        assertEquals(3, jdbc.queryForObject("select count(*) from activity_count", Integer.class), "no new rows");
        Map<String, Object> open = jdbc.queryForMap("select clicks, people from activity_count where action = 'OPEN_DOCUMENT' and day = "
                + TODAY + " and entity_type = ''");
        assertEquals(4L, ((Number) open.get("clicks")).longValue());
        assertEquals(3L, ((Number) open.get("people")).longValue());
        assertEquals(5L, jdbc.queryForObject("select clicks from activity_count where action = 'OPEN_TAB' and detail = 'summary'", Long.class));
    }

    private static void migrate(DriverManagerDataSource ds, String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").target(target).load().migrate();
    }
}
