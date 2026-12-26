package com.eqomply.rbisimplify.activity;

import com.eqomply.rbisimplify.activity.ActivityDtos.ActivityReport;
import com.eqomply.rbisimplify.activity.ActivityDtos.ActivityRequest;
import com.eqomply.rbisimplify.activity.ActivityDtos.DocumentClicks;
import com.eqomply.rbisimplify.activity.ActivityDtos.TabClicks;
import com.eqomply.rbisimplify.common.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/** Runs on a real PostgreSQL, because the upsert and the date arithmetic are PostgreSQL's own. */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(ActivityService.class)
@Testcontainers(disabledWithoutDocker = true)
class ActivityServiceTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired ActivityService service;
    @Autowired JdbcTemplate jdbc;

    String CODE, POPULAR;

    @BeforeEach
    void pickDocuments() {
        List<String> codes = jdbc.queryForList("select code from document order by code limit 2", String.class);
        CODE = codes.get(0);
        POPULAR = codes.get(1);
    }

    private void open(String code, boolean firstToday) {
        service.count(new ActivityRequest(ActivityAction.OPEN_DOCUMENT, code, null, firstToday));
    }

    private DocumentClicks only(ActivityReport r) {
        assertEquals(1, r.documents().size());
        return r.documents().get(0);
    }

    @Test
    void countsPeopleAndOpens() {
        open(CODE, true); open(CODE, false); open(CODE, true); // two people, one came back
        DocumentClicks d = only(service.report(7));
        assertEquals(2, d.people());
        assertEquals(3, d.opens());
        assertEquals(0, d.rbiClicks());
    }

    @Test
    void countsClicksToRbiSeparately() {
        service.count(new ActivityRequest(ActivityAction.OPEN_RBI, CODE, null, true));
        DocumentClicks d = only(service.report(7));
        assertEquals(1, d.rbiClicks());
        assertEquals(0, d.opens());
        assertEquals(0, d.people()); // only an open can count a person
    }

    @Test
    void addsUpTabsAcrossDocuments() {
        service.count(new ActivityRequest(ActivityAction.OPEN_TAB, CODE, "summary", false));
        service.count(new ActivityRequest(ActivityAction.OPEN_TAB, POPULAR, "summary", false));
        assertEquals(List.of(new TabClicks("summary", 2)), service.report(7).tabs());
    }

    @Test
    void refusesAnUnknownDocument() {
        assertThrows(NotFoundException.class, () -> open("no-such-code", true));
        assertEquals(0, jdbc.queryForObject("select count(*) from activity_count", Long.class));
    }

    @Test
    void keepsTotalsOfADeletedDocument() {
        jdbc.update("""
                insert into document (regulator_id, code, doc_type, title, issued_on)
                select id, 'test-deleted', 'Circular', 'Soon gone', current_date from regulator order by id limit 1""");
        open("test-deleted", true);
        jdbc.update("delete from document where code = 'test-deleted'");
        DocumentClicks d = only(service.report(7));
        assertEquals("test-deleted", d.title());
        assertNull(d.type());
        assertEquals(1, d.people());
    }

    @Test
    void leavesOutOlderDays() {
        jdbc.update("""
                insert into activity_count (day, document_code, action, clicks, people)
                values ((now() at time zone 'Asia/Kolkata')::date - 7, ?, 'OPEN_DOCUMENT', 5, 5)""", CODE);
        assertTrue(service.report(7).documents().isEmpty());
        assertEquals(5, only(service.report(8)).opens());
    }

    @Test
    void mostPeopleFirst() {
        open(CODE, true); open(CODE, false); open(CODE, false);
        open(POPULAR, true); open(POPULAR, true);
        assertEquals(List.of(POPULAR, CODE), service.report(7).documents().stream().map(DocumentClicks::documentCode).toList());
    }

    @Test
    void refusesABadPeriod() {
        assertThrows(IllegalArgumentException.class, () -> service.report(0));
        assertThrows(IllegalArgumentException.class, () -> service.report(366));
    }

    @Test
    void refusesATabClickWithoutATab() {
        assertThrows(IllegalArgumentException.class,
                () -> service.count(new ActivityRequest(ActivityAction.OPEN_TAB, CODE, null, false)));
    }

    /** Outside the test transaction, so the clicks really race each other on separate connections. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void countsEveryoneWhoClicksAtOnce() throws Exception {
        try (var pool = Executors.newFixedThreadPool(8)) {
            var done = IntStream.range(0, 40).mapToObj(i -> pool.submit(() -> open(CODE, true))).toList();
            for (var f : done) f.get();
        }
        try {
            DocumentClicks d = only(service.report(7));
            assertEquals(40, d.people());
            assertEquals(40, d.opens());
        } finally {
            jdbc.update("delete from activity_count");
        }
    }
}
