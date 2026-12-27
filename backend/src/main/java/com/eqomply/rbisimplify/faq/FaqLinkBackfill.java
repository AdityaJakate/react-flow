package com.eqomply.rbisimplify.faq;

import com.eqomply.rbisimplify.faq.FaqLinker.FaqLinkRow;
import com.eqomply.rbisimplify.faq.FaqLinker.LinkableDocument;
import com.eqomply.rbisimplify.faq.FaqLinker.LinkableItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Rebuilds faq_link from the stored questions and our published documents ({@link FaqLinker}), in one transaction, so
 * links follow new FAQs, new documents and paragraphs. Runs at start-up and after each nightly RBI import (as part of
 * the FAQ step, whether or not RBI was read that night); {@link #runNow()} is public.
 */
@Component
@Order(27)
public class FaqLinkBackfill implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(FaqLinkBackfill.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final AtomicReference<Report> last = new AtomicReference<>();

    public FaqLinkBackfill(JdbcTemplate jdbc, TransactionTemplate tx, Clock clock) {
        this.jdbc = jdbc; this.tx = tx; this.clock = clock;
    }

    public record Report(Instant ranAt, int items, int documents, Map<String, Integer> links) {}

    @Override
    public void run(ApplicationArguments args) { runNow(); }

    public Report runNow() {
        List<LinkableItem> items = items();
        List<LinkableDocument> docs = items.isEmpty() ? List.of() : documents();
        FaqLinker linker = new FaqLinker(docs);
        List<FaqLinkRow> rows = new ArrayList<>();
        for (LinkableItem it : items) rows.addAll(linker.links(it));
        tx.executeWithoutResult(s -> {
            jdbc.update("delete from faq_link");
            jdbc.batchUpdate("insert into faq_link (faq_item_id, document_id, para, link_kind, matched_on) values (?, ?, ?, ?, ?)",
                    rows.stream().map(r -> new Object[]{r.itemId(), r.documentId(), r.para(), r.kind().dbValue(), r.matchedOn()}).toList());
        });
        Map<String, Integer> byKind = new LinkedHashMap<>();
        Map<FaqLinkKind, Integer> counts = new EnumMap<>(FaqLinkKind.class);
        for (FaqLinkRow r : rows) counts.merge(r.kind(), 1, Integer::sum);
        for (FaqLinkKind k : FaqLinkKind.values()) byKind.put(k.dbValue(), counts.getOrDefault(k, 0));
        Report report = new Report(Instant.now(clock), items.size(), docs.size(), byKind);
        last.set(report);
        log.info("FAQ links: {} questions against {} documents: {}", items.size(), docs.size(), byKind);
        return report;
    }

    public Report lastRun() { return last.get(); }

    private List<LinkableItem> items() {
        return jdbc.query("""
                select i.id, f.title, i.question, i.answer, i.citations::text
                  from faq_item i join rbi_faq f on f.id = i.faq_id order by f.id, i.sort_order""",
                (rs, n) -> new LinkableItem(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        FaqStore.citations(rs.getString(5))));
    }

    private List<LinkableDocument> documents() {
        Map<Long, List<String>> paras = new HashMap<>();
        jdbc.query("select document_id, no from paragraph order by document_id, sort_order, id",
                rs -> { paras.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>()).add(rs.getString(2)); });
        return jdbc.query("select id, code, title, doc_type, source_url, ref_no from document where published order by issued_on desc, id",
                (rs, n) -> new LinkableDocument(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                        rs.getString(6), paras.getOrDefault(rs.getLong(1), List.of())));
    }
}
