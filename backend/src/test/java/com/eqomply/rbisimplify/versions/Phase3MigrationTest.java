package com.eqomply.rbisimplify.versions;

import com.eqomply.rbisimplify.obligation.QuoteSpan;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * V67 to V70 on a database that already has the seeded register and stored paragraph text: one version per paragraph
 * (numbers repeated in a chapter and paragraphs with no number get their own address), made by import for RBI's text
 * and by editor otherwise, valid from the document's issue date, with the same SHA as the Java code; no duty lost;
 * the new reasons accepted and others still refused. TEST DATA: the paragraph texts were written for this test.
 */
@Testcontainers(disabledWithoutDocker = true)
class Phase3MigrationTest {
    @Container
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    @Test
    void phase3MigrationsBackfillOneVersionPerParagraphAndKeepEveryDuty() {
        DriverManagerDataSource ds = new DriverManagerDataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword());
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        migrate(ds, "66");
        int duties = jdbc.queryForObject("select count(*) from obligation", Integer.class);
        assertTrue(duties > 1000, "the seeded register is there");
        long rbi = jdbc.queryForObject("""
                insert into document (regulator_id, code, doc_type, title, issued_on, effective_on, text_status, published)
                select id, 'md-mig', 'Master Direction', 'Directions read from RBI (TEST DATA)', date '2023-04-01', date '2023-05-01', 'Loaded', true
                  from regulator where code = 'RBI' returning id""", Long.class);
        long editor = jdbc.queryForObject("""
                insert into document (regulator_id, code, doc_type, title, issued_on, published)
                select id, 'mc-mig', 'Master Circular', 'An editor''s text (TEST DATA)', date '2019-07-01', true from regulator where code = 'RBI' returning id""", Long.class);
        long c1 = jdbc.queryForObject("insert into chapter (document_id, code, name, sort_order) values (?, 'c1', 'Chapter I', 1) returning id", Long.class, rbi);
        long c2 = jdbc.queryForObject("insert into chapter (document_id, code, name, sort_order) values (?, 'c2', 'Chapter II', 2) returning id", Long.class, rbi);
        long e1 = jdbc.queryForObject("insert into chapter (document_id, code, name, sort_order) values (?, 'c1', 'Text', 1) returning id", Long.class, editor);
        String unicode = "An NBFC shall pay ₹5 lakh – “at once”.";
        jdbc.update("insert into paragraph (chapter_id, document_id, no, body, sort_order) values (?, ?, '1', 'One.', 1), (?, ?, '2', ?, 2), "
                + "(?, ?, '2', 'Two again.', 3), (?, ?, '', 'No number.', 4), (?, ?, '2', 'Chapter two.', 1), (?, ?, '1', null, 1)",
                c1, rbi, c1, rbi, unicode, c1, rbi, c1, rbi, c2, rbi, e1, editor);
        int paragraphs = jdbc.queryForObject("select count(*) from paragraph", Integer.class);

        migrate(ds, null);

        assertEquals(duties, jdbc.queryForObject("select count(*) from obligation", Integer.class), "no duty lost");
        assertEquals(paragraphs, jdbc.queryForObject("select count(*) from paragraph_version", Integer.class), "one version per paragraph");
        assertEquals(0, jdbc.queryForObject("select count(*) from paragraph p where not exists (select 1 from paragraph_version v where v.paragraph_id = p.id)",
                Integer.class));
        List<Map<String, Object>> vs = jdbc.queryForList("""
                select address, made_by, valid_from::text as from, valid_to, body, sha from paragraph_version where document_id = ? order by chapter_sort, sort_order""", rbi);
        assertEquals(List.of("c1/1", "c1/2", "c1/2#2", "c1/#p4", "c2/2"), vs.stream().map(v -> v.get("address")).toList());
        for (Map<String, Object> v : vs) {
            assertEquals("import", v.get("made_by"));
            assertEquals("2023-04-01", v.get("from"), "valid from the issue date");
            assertNull(v.get("valid_to"));
            assertEquals(QuoteSpan.sha((String) v.get("body")), v.get("sha"), "the SQL SHA is the Java one, for any text");
        }
        Map<String, Object> ed = jdbc.queryForMap("select made_by, valid_from::text as from, sha from paragraph_version where document_id = ?", editor);
        assertEquals("editor", ed.get("made_by"), "text not read from RBI's page is an editor's");
        assertEquals("2019-07-01", ed.get("from"));
        assertNull(ed.get("sha"), "no text, no fingerprint");
        assertThrows(Exception.class, () -> jdbc.update("""
                insert into paragraph_version (document_id, address, valid_from, made_by) values (?, 'c1/1', date '2024-01-01', 'import')""", rbi),
                "one open version per paragraph");

        // The new reasons are accepted; anything else is still refused.
        String code = jdbc.queryForObject("select code from obligation order by id limit 1", String.class);
        jdbc.update("update obligation set retired_reason = 'amended', reopened_reason = 'rbi_text_changed' where code = ?", code);
        jdbc.update("update obligation set reopened_reason = 'amendment_applied' where code = ?", code);
        assertThrows(Exception.class, () -> jdbc.update("update obligation set retired_reason = 'moved' where code = ?", code));
        jdbc.update("insert into obligation_review (obligation_code, verdict, reason_code, actor) values (?, 'reopen', 'amendment_applied', 'amendment:nt-1')", code);
        jdbc.update("insert into obligation_review (obligation_code, verdict, reason_code, actor) values (?, 'accept', 'other', 'asha')", code);
        assertThrows(Exception.class, () -> jdbc.update("insert into obligation_review (obligation_code, verdict, actor) values (?, 'approve', 'x')", code));
        assertEquals(1, jdbc.queryForObject("select count(*) from pg_constraint where conname = 'obligation_review_verdict_check'", Integer.class),
                "the old check was replaced, not doubled");
        jdbc.update("insert into obligation_successor (retired_code, kind, cause, decided_by, actor) values (?, 'unknown', 'document_ended', 'rules', 'rules')", code);
        assertThrows(Exception.class, () -> jdbc.update("update obligation_successor set successor_code = ? where retired_code = ?", code, code),
                "only carried_into and changed_in name a successor");
    }

    private static void migrate(DriverManagerDataSource ds, String target) {
        var config = Flyway.configure().dataSource(ds).locations("classpath:db/migration");
        if (target != null) config.target(target);
        config.load().migrate();
    }
}
