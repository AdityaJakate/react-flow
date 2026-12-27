package com.eqomply.rbisimplify.returns;

import com.eqomply.rbisimplify.returns.ReturnFilers.Type;
import com.eqomply.rbisimplify.returns.ReturnMentions.Mention;
import com.eqomply.rbisimplify.returns.ReturnMentions.ReturnRef;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Rebuilds obligation_return: which duties name which RBI return ({@link ReturnMentions}). Reads every obligation that
 * is not retired (title, plain words and the quote when it is verified RBI text) and replaces the whole table in one
 * transaction, so it follows new AI runs, editors' changes and new returns. Runs at start-up after the backfills that
 * set duty texts, and every morning (app.returns.cron, default 05:40 IST); {@link #runNow()} is public for an admin button.
 */
@Component
@Order(26)
public class ReturnLinkBackfill implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ReturnLinkBackfill.class);
    /** Each morning (app.returns.cron). A placeholder, so the admin's How it works page reads the same schedule. */
    public static final String CRON = "${app.returns.cron:0 40 5 * * *}";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private final Clock clock;
    private final AtomicReference<Report> last = new AtomicReference<>();

    public ReturnLinkBackfill(JdbcTemplate jdbc, TransactionTemplate tx, ObjectMapper json, Clock clock) {
        this.jdbc = jdbc; this.tx = tx; this.json = json; this.clock = clock;
    }

    public record Report(Instant ranAt, int returns, int obligationsRead, int links, int obligationsLinked, int returnsLinked) {}

    @Override
    public void run(ApplicationArguments args) { runNow(); }

    @Scheduled(cron = CRON, zone = "Asia/Kolkata")
    public void scheduled() { runNow(); }

    public Report runNow() {
        List<ReturnRef> returns = jdbc.query("select id, code, name, filer from rbi_return order by id",
                (rs, i) -> new ReturnRef(rs.getLong(1), rs.getString(2), rs.getString(3), ReturnFilers.entityTypes(rs.getString(4))));
        ReturnMentions mentions = new ReturnMentions(returns);
        Map<Long, Set<Type>> documentTypes = new HashMap<>();
        List<Object[]> links = new ArrayList<>();
        int[] read = {0};
        jdbc.query("""
                select o.id, o.title, o.plain, case when o.quote_verified then o.quote end, o.document_id, d.applicability::text
                  from obligation o join document d on d.id = o.document_id
                 where o.retired_at is null
                 order by o.id""", rs -> {
            read[0]++;
            String rule = rs.getString(6);
            Set<Type> types = documentTypes.computeIfAbsent(rs.getLong(5), k -> EntityTypesInRule.of(readJson(rule)));
            List<String> texts = Arrays.asList(rs.getString(2), rs.getString(3), rs.getString(4));
            for (Mention m : mentions.in(texts, types)) links.add(new Object[]{rs.getLong(1), m.returnId(), m.on().dbValue()});
        });
        tx.executeWithoutResult(s -> {
            jdbc.update("delete from obligation_return");
            jdbc.batchUpdate("insert into obligation_return (obligation_id, return_id, matched_on) values (?, ?, ?)", links);
        });
        Report r = new Report(Instant.now(clock), returns.size(), read[0], links.size(),
                (int) links.stream().map(a -> a[0]).distinct().count(), (int) links.stream().map(a -> a[1]).distinct().count());
        last.set(r);
        log.info("Returns: {} links from {} obligations to {} of {} returns", r.links(), r.obligationsLinked(), r.returnsLinked(), r.returns());
        return r;
    }

    public Report lastRun() { return last.get(); }

    private JsonNode readJson(String text) {
        if (text == null) return null;
        try {
            return json.readTree(text);
        } catch (Exception e) {
            throw new IllegalStateException("A document's applicability is not JSON: " + text, e);
        }
    }
}
