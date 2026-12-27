package com.eqomply.rbisimplify.crosswalk;

import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.document.TextReadDates;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Date;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Reads the repeal list of every published document that has RBI's text stored ({@link RepealAnnexParser}) and keeps
 * its rows in circular_crosswalk as source md_annex, pointing at that document. A document's rows are replaced
 * whole each run, so a list that changed or went away is followed; rows from RBI's withdrawn list and editors' rows are
 * never touched. Runs at start-up after the seed and every morning (app.crosswalk.cron, default 05:30 IST);
 * {@link #runNow()} is public for an admin "run now" button.
 */
@Component
@Order(25)
public class CrosswalkBackfill implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(CrosswalkBackfill.class);
    /** Each morning (app.crosswalk.cron). A placeholder, so the admin's How it works page reads the same schedule. */
    public static final String CRON = "${app.crosswalk.cron:0 30 5 * * *}";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final DocumentRepository documents;
    private final TextReadDates readDates;
    private final Clock clock;
    private final AtomicReference<Report> last = new AtomicReference<>();

    public CrosswalkBackfill(JdbcTemplate jdbc, TransactionTemplate tx, DocumentRepository documents,
                             TextReadDates readDates, Clock clock) {
        this.jdbc = jdbc; this.tx = tx; this.documents = documents; this.readDates = readDates; this.clock = clock;
    }

    /** @param documentsWithText documents whose stored text was read; documentsWithList those that hold a repeal list */
    public record Report(Instant ranAt, int documentsWithText, int documentsWithList, int rows) {}

    @Override
    public void run(ApplicationArguments args) { runNow(); }

    @Scheduled(cron = CRON, zone = "Asia/Kolkata")
    public void scheduled() { runNow(); }

    public Report runNow() {
        Map<Long, List<StoredParagraph>> texts = storedTexts();
        List<Long> hadRows = jdbc.queryForList("select distinct to_document_id from circular_crosswalk where source = 'md_annex' and to_document_id is not null", Long.class);
        int withList = 0, rows = 0;
        for (Map.Entry<Long, List<StoredParagraph>> e : texts.entrySet()) {
            List<RepealedCircular> found = RepealAnnexParser.parse(e.getValue());
            if (found.isEmpty() && !hadRows.contains(e.getKey())) continue;
            Document d = documents.findById(e.getKey()).orElseThrow();
            replace(d, found);
            if (!found.isEmpty()) { withList++; rows += found.size(); }
        }
        for (Long gone : hadRows) if (!texts.containsKey(gone)) tx.executeWithoutResult(s -> deleteRows(gone));
        Report r = new Report(Instant.now(clock), texts.size(), withList, rows);
        last.set(r);
        log.info("Crosswalk: {} documents with RBI text, {} with a repeal list, {} rows", r.documentsWithText(), withList, rows);
        return r;
    }

    public Report lastRun() { return last.get(); }

    private void replace(Document d, List<RepealedCircular> found) {
        LocalDate readOn = readDates.of(d);
        tx.executeWithoutResult(s -> {
            deleteRows(d.id);
            List<Object[]> args = new ArrayList<>();
            for (RepealedCircular c : found) {
                args.add(new Object[]{c.refNo(), c.title(), c.date() == null ? null : Date.valueOf(c.date()), c.serial(),
                        d.id, c.namedInPara(), d.sourceUrl, readOn == null ? null : Date.valueOf(readOn)});
            }
            jdbc.batchUpdate("""
                    insert into circular_crosswalk (old_ref_no, old_title, old_date, list_serial, to_document_id, to_para, source, source_url, read_on)
                    values (?, ?, ?, ?, ?, ?, 'md_annex', ?, ?)""", args);
        });
    }

    private void deleteRows(long documentId) {
        jdbc.update("delete from circular_crosswalk where source = 'md_annex' and to_document_id = ?", documentId);
    }

    /** Each published document's stored paragraphs, in reading order. */
    private Map<Long, List<StoredParagraph>> storedTexts() {
        Map<Long, List<StoredParagraph>> out = new LinkedHashMap<>();
        jdbc.query("""
                select p.document_id, p.no, p.heading, p.body
                  from paragraph p join chapter c on c.id = p.chapter_id join document d on d.id = p.document_id
                 where d.published
                 order by p.document_id, c.sort_order, c.id, p.sort_order, p.id""",
                rs -> { out.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                        .add(new StoredParagraph(rs.getString(2), rs.getString(3), rs.getString(4))); });
        return out;
    }
}
