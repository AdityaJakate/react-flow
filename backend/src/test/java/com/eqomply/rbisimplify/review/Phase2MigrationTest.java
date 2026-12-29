package com.eqomply.rbisimplify.review;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * V56 to V66 on a database that already has the seeded duties, checked duties and readers' reports with contacts:
 * every contact is copied before its column goes, statuses map, checked duties keep a first verdict, nothing about the
 * duties is lost, and the review record refuses updates and direct deletes but still goes with its duty.
 */
@Testcontainers(disabledWithoutDocker = true)
class Phase2MigrationTest {
    @Container
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final String MESSAGE = "The date in this duty looks wrong to me.";

    @Test
    void phase2MigrationsKeepEveryContactAndEveryDuty() {
        DriverManagerDataSource ds = new DriverManagerDataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword());
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        migrate(ds, "55");
        int duties = jdbc.queryForObject("select count(*) from obligation", Integer.class);
        assertTrue(duties > 1000, "the seeded register is there");
        List<String> codes = jdbc.queryForList("select code from obligation order by code limit 2", String.class);
        String checked = codes.get(0), other = codes.get(1);
        jdbc.update("update obligation set review_state = 'reviewed', reviewed_by = 'asha', reviewed_at = now() where code = ?", checked);
        long open = report(jdbc, checked, "asha@gmail.com", "new");
        long closed = report(jdbc, checked, " 9876543210 ", "done");
        long blank = report(jdbc, other, "   ", "done");
        long none = report(jdbc, other, null, "new");
        jdbc.update("update error_report set created_at = now() - interval '200 days' where id = ?", closed);

        migrate(ds, null);

        assertEquals(duties, jdbc.queryForObject("select count(*) from obligation", Integer.class), "no duty lost");
        assertEquals(duties, jdbc.queryForObject("select count(*) from obligation where bearer = 'entity'", Integer.class));
        assertEquals(List.of(), jdbc.queryForList("""
                select column_name from information_schema.columns where table_name = 'error_report' and column_name = 'contact'""",
                String.class), "the contact column is gone");
        Map<Long, String> contacts = new java.util.HashMap<>();
        jdbc.query("select report_id, contact from report_contact", rs -> { contacts.put(rs.getLong(1), rs.getString(2)); });
        assertEquals(Map.of(open, "asha@gmail.com", closed, " 9876543210 "), contacts, "every contact copied as it was; blanks had none");
        assertFalse(contacts.containsKey(blank));
        assertFalse(contacts.containsKey(none));

        assertEquals("received", status(jdbc, open));
        assertEquals("no_change", status(jdbc, closed));
        assertNull(jdbc.queryForObject("select delete_after from report_contact where report_id = ?", LocalDate.class, open));
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        LocalDate deleteAfter = jdbc.queryForObject("select delete_after from report_contact where report_id = ?", LocalDate.class, closed);
        assertFalse(deleteAfter.isBefore(today.plusDays(89)), "an old closed report's contact is kept 90 days from the migration, not deleted at once");

        Map<String, Object> first = jdbc.queryForMap("select verdict, actor, note from obligation_review where obligation_code = ?", checked);
        assertEquals("accept", first.get("verdict"));
        assertEquals("asha", first.get("actor"));
        assertEquals(0, jdbc.queryForObject("select count(*) from obligation_review where obligation_code = ?", Integer.class, other));

        assertThrows(Exception.class, () -> jdbc.update("update obligation_review set note = 'x'"), "no updates");
        assertThrows(Exception.class, () -> jdbc.update("delete from obligation_review"), "no direct deletes");
        assertEquals(1, jdbc.queryForObject("select count(*) from obligation_review", Integer.class));
        jdbc.update("delete from obligation where code = ?", checked);
        assertEquals(0, jdbc.queryForObject("select count(*) from obligation_review", Integer.class), "the record goes with its duty");
        assertEquals(0, jdbc.queryForObject("select count(*) from report_contact", Integer.class), "and so do its reports' contacts");
    }

    private static long report(JdbcTemplate jdbc, String code, String contact, String status) {
        return jdbc.queryForObject("insert into error_report (obligation_code, message, contact, status) values (?, ?, ?, ?) returning id",
                Long.class, code, MESSAGE, contact, status);
    }

    private static String status(JdbcTemplate jdbc, long id) {
        return jdbc.queryForObject("select status from error_report where id = ?", String.class, id);
    }

    private static void migrate(DriverManagerDataSource ds, String target) {
        var c = Flyway.configure().dataSource(ds).locations("classpath:db/migration");
        if (target != null) c = c.target(target);
        c.load().migrate();
    }
}
