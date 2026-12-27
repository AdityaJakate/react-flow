package com.eqomply.rbisimplify.activity;

import com.eqomply.rbisimplify.activity.ActivityDtos.ActivityReport;
import com.eqomply.rbisimplify.activity.ActivityDtos.ActivityRequest;
import com.eqomply.rbisimplify.activity.ActivityDtos.DocumentClicks;
import com.eqomply.rbisimplify.activity.ActivityDtos.EntityTypeClicks;
import com.eqomply.rbisimplify.activity.ActivityDtos.EntityTypeRow;
import com.eqomply.rbisimplify.activity.ActivityDtos.TabClicks;
import com.eqomply.rbisimplify.common.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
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

/**
 * Runs on a real PostgreSQL, because the upsert and the date arithmetic are PostgreSQL's own. A JPA slice, because the
 * entity type filter is checked with EntityTypeRepository.
 */
@DataJpaTest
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
        assertThrows(IllegalArgumentException.class, () -> service.report(-1));
        assertThrows(IllegalArgumentException.class, () -> service.report(366));
    }

    // ---------- by entity type (decision 0006) ----------

    private void openAs(String code, String entityType, boolean firstToday) {
        service.count(new ActivityRequest(ActivityAction.OPEN_DOCUMENT, code, null, firstToday, entityType));
    }

    private static List<String> codes(ActivityReport r) {
        return r.documents().stream().map(DocumentClicks::documentCode).toList();
    }

    private void addRow(int daysAgo, String code, String action, String entityType, long clicks, long people) {
        jdbc.update("""
                insert into activity_count (day, document_code, action, entity_type, clicks, people)
                values ((now() at time zone 'Asia/Kolkata')::date - ?, ?, ?, ?, ?, ?)""", daysAgo, code, action, entityType, clicks, people);
    }

    @Test
    void keepsAKnownEntityTypeAndCountsAnythingElseAsNotPicked() {
        openAs(CODE, "NBFC", true);
        openAs(CODE, "made-up", true);
        openAs(CODE, null, true);
        openAs(CODE, "  ", false);
        assertEquals(List.of("", "NBFC"), jdbc.queryForList("select entity_type from activity_count order by entity_type", String.class));
        assertEquals(2, jdbc.queryForObject("select people from activity_count where entity_type = ''", Long.class));
        assertEquals(3, jdbc.queryForObject("select clicks from activity_count where entity_type = ''", Long.class));
    }

    @Test
    void narrowsDocumentsAndTabsToOneEntityType() {
        openAs(CODE, "NBFC", true);
        openAs(POPULAR, "SCB", true);
        openAs(POPULAR, null, true);
        service.count(new ActivityRequest(ActivityAction.OPEN_TAB, CODE, "summary", false, "NBFC"));
        assertEquals(List.of(CODE), codes(service.report(7, "NBFC")));
        assertEquals(List.of(POPULAR), codes(service.report(7, ActivityService.NOT_PICKED)));
        assertEquals(List.of(POPULAR, CODE), codes(service.report(7, null)), "everyone: two people opened POPULAR");
        assertEquals(List.of(new TabClicks("summary", 1)), service.report(7, "NBFC").tabs());
        assertTrue(service.report(7, "SCB").tabs().isEmpty());
    }

    @Test
    void allTimeCountsEveryDay() {
        addRow(400, CODE, "OPEN_DOCUMENT", "", 5, 5);
        assertTrue(service.report(365).documents().isEmpty());
        assertEquals(5, only(service.report(ActivityService.ALL_TIME)).opens());
    }

    @Test
    void totalsPerEntityTypeForEachPeriod() {
        addRow(0, CODE, "OPEN_DOCUMENT", "NBFC", 3, 2);
        addRow(10, POPULAR, "OPEN_DOCUMENT", "NBFC", 4, 4);
        addRow(100, CODE, "OPEN_DOCUMENT", "", 1, 1);
        addRow(0, CODE, "OPEN_RBI", "SCB", 2, 0);
        EntityTypeClicks t = service.byEntityType();
        assertEquals(List.of(1, 7, 30, 90, 0), t.periods());
        assertEquals(List.of(
                new EntityTypeRow("NBFC", nameOf("NBFC"), List.of(2L, 2L, 6L, 6L, 6L), List.of(3L, 3L, 7L, 7L, 7L), List.of(0L, 0L, 0L, 0L, 0L)),
                new EntityTypeRow(null, "Not picked yet", List.of(0L, 0L, 0L, 0L, 1L), List.of(0L, 0L, 0L, 0L, 1L), List.of(0L, 0L, 0L, 0L, 0L)),
                new EntityTypeRow("SCB", nameOf("SCB"), List.of(0L, 0L, 0L, 0L, 0L), List.of(0L, 0L, 0L, 0L, 0L), List.of(2L, 2L, 2L, 2L, 2L))),
                t.rows(), "most people of all time first");
    }

    /** Clicks 2^i on the i-th edge day, so every period's total says exactly which days it took in. */
    private static final int[] EDGE_DAYS = {0, 1, 6, 7, 29, 30, 89, 90};

    private void addEdgeRows(String entityType) {
        for (int i = 0; i < EDGE_DAYS.length; i++) addRow(EDGE_DAYS[i], CODE, "OPEN_DOCUMENT", entityType, 1L << i, 1L << i);
    }

    @Test
    void aPeriodOfNDaysIsTodayAndTheNMinusOneDaysBefore() {
        addEdgeRows("");
        assertEquals(1, only(service.report(1)).opens(), "1: today only");
        assertEquals(1 + 2 + 4, only(service.report(7)).opens(), "7: days ago 0 to 6");
        assertEquals(1 + 2 + 4 + 8 + 16, only(service.report(30)).opens(), "30: days ago 0 to 29");
        assertEquals(1 + 2 + 4 + 8 + 16 + 32 + 64, only(service.report(90)).opens(), "90: days ago 0 to 89");
        assertEquals(255, only(service.report(ActivityService.ALL_TIME)).opens());
        assertEquals(1 + 2 + 4, only(service.report(7)).people());
    }

    @Test
    void theEntityTypeTableUsesTheSamePeriodEdges() {
        addEdgeRows("NBFC");
        List<Long> expected = List.of(1L, 1L + 2 + 4, 1L + 2 + 4 + 8 + 16, 1L + 2 + 4 + 8 + 16 + 32 + 64, 255L);
        EntityTypeRow nbfc = only(service.byEntityType());
        assertEquals(expected, nbfc.people());
        assertEquals(expected, nbfc.opens());
    }

    @Test
    void leavesOutATypeWithOnlyTabClicks() {
        addRow(0, CODE, "OPEN_TAB", "SCB", 5, 0);
        addRow(0, CODE, "OPEN_DOCUMENT", "NBFC", 1, 1);
        assertEquals("NBFC", only(service.byEntityType()).entityType());
    }

    private static EntityTypeRow only(EntityTypeClicks t) {
        assertEquals(1, t.rows().size(), t.rows().toString());
        return t.rows().get(0);
    }

    @Test
    void notPickedComesAfterTheTypesOnATie() {
        addRow(0, CODE, "OPEN_DOCUMENT", "", 1, 1);
        addRow(0, CODE, "OPEN_DOCUMENT", "SCB", 1, 1);
        addRow(0, CODE, "OPEN_DOCUMENT", "NBFC", 1, 1);
        List<String> order = service.byEntityType().rows().stream().map(EntityTypeRow::name).toList();
        assertEquals(3, order.size());
        assertEquals("Not picked yet", order.get(2));
        assertEquals(order.subList(0, 2).stream().sorted().toList(), order.subList(0, 2), "types by name");
    }

    @Test
    void refusesAnUnknownEntityTypeWithTheOneMessage() {
        var e = assertThrows(IllegalArgumentException.class, () -> service.report(7, "XYZ"));
        assertEquals("No entity type has the code XYZ.", e.getMessage());
    }

    @Test
    void noClicksNoRows() {
        assertTrue(service.byEntityType().rows().isEmpty());
    }

    private String nameOf(String code) {
        return jdbc.queryForObject("select name from entity_type where code = ?", String.class, code);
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
