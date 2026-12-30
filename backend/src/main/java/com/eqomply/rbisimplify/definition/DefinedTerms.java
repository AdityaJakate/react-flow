package com.eqomply.rbisimplify.definition;

import com.eqomply.rbisimplify.ai.AiSimplifyService;
import com.eqomply.rbisimplify.document.ParagraphVersionsChanged;
import com.eqomply.rbisimplify.obligation.*;
import com.eqomply.rbisimplify.review.ReviewAudits;
import com.eqomply.rbisimplify.review.ReviewRecorder;
import com.eqomply.rbisimplify.review.Verdict;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.*;

/**
 * Keeps each document's defined terms ({@link DefinitionParser}) in defined_term and which duties use them in
 * obligation_term. When the words of a definition change or it goes, every live duty using the term goes back to "to
 * check"; a checked one (or one waiting for a second check) gets a review row (verdict reopen, reason
 * definition_changed), so no editor's work is lost. Reads again after each AI reading, after RBI's text changes
 * ({@link ParagraphVersionsChanged}) and in the daily read-defined-terms job.
 */
@Service
@Order(20)
public class DefinedTerms implements AiSimplifyService.AfterReading {
    private static final Logger log = LoggerFactory.getLogger(DefinedTerms.class);
    /** Who sends a duty back when a definition changes on a reading that names no amendment. */
    public static final String ACTOR = "definitions";

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final TransactionTemplate tx;
    private final ObligationRepository obligations;
    private final ReviewRecorder recorder;
    private final ReviewAudits audits;
    private final ObligationChangeLog changeLog;
    private final Clock clock;

    public DefinedTerms(JdbcTemplate jdbc, PlatformTransactionManager txm, ObligationRepository obligations, ReviewRecorder recorder,
                        ReviewAudits audits, ObligationChangeLog changeLog, Clock clock) {
        this.jdbc = jdbc; this.named = new NamedParameterJdbcTemplate(jdbc); this.obligations = obligations; this.recorder = recorder;
        this.audits = audits; this.changeLog = changeLog; this.clock = clock;
        this.tx = new TransactionTemplate(txm);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * What reading one document's terms did: terms it defines now, new ones, ones whose words changed, ones gone,
     * duty-term links written, and checked duties sent back.
     */
    public record Report(int terms, int added, int changed, int removed, int links, int reopened) {
        public static final Report NONE = new Report(0, 0, 0, 0, 0, 0);

        public Report plus(Report o) {
            return new Report(terms + o.terms, added + o.added, changed + o.changed, removed + o.removed, links + o.links, reopened + o.reopened);
        }
    }

    @Override
    public void afterReading(long documentId) {
        refresh(documentId, null);
    }

    /** RBI's text changed: its definitions are read again, and duties using a changed one go back to check. */
    @EventListener
    public void onVersionsChanged(ParagraphVersionsChanged e) {
        try {
            refresh(e.documentId(), e.cause());
        } catch (RuntimeException ex) {
            log.warn("Reading the defined terms of {} after its text changed: {}", e.documentCode(), ex.toString());
        }
    }

    /**
     * Reads the document's definitions again, sends back the duties using a definition whose words changed or that went,
     * and links the duties of the document (and of the amendments that change it) to the terms they use. Its own
     * transaction.
     *
     * @param cause what changed the text ("import", "amendment:&lt;code&gt;"), or null for an ordinary reading
     */
    public Report refresh(long documentId, String cause) {
        Report r = tx.execute(s -> refreshNow(documentId, cause));
        return r == null ? Report.NONE : r;
    }

    private record Stored(long id, String term, String sha, String address, String body) {}

    private Report refreshNow(long documentId, String cause) {
        List<DefinitionParser.Source> sources = new ArrayList<>();
        List<ParagraphIndex.Para> paras = new ArrayList<>();
        jdbc.query("""
                select p.no, c.code, c.name, p.heading, p.body, p.note from paragraph p join chapter c on c.id = p.chapter_id
                 where p.document_id = ? order by c.sort_order, p.sort_order""", rs -> {
            String no = rs.getString(1), code = rs.getString(2), name = rs.getString(3), body = rs.getString(5), note = rs.getString(6);
            sources.add(new DefinitionParser.Source(no, code, name, rs.getString(4), body, false));
            if (note != null && !note.isBlank()) sources.add(new DefinitionParser.Source(no, code, name, null, note, true));
            paras.add(new ParagraphIndex.Para(no, code, name, body));
        }, documentId);
        ParagraphIndex index = new ParagraphIndex(paras, null);
        List<DefinitionParser.Definition> defs = DefinitionParser.parse(sources);

        Map<String, Stored> stored = new LinkedHashMap<>();
        jdbc.query("select id, term, body_sha, address, body from defined_term where document_id = ?",
                rs -> { stored.put(rs.getString(2), new Stored(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5))); },
                documentId);
        // On a reading that no text change caused, a definition whose stored words still stand in RBI's text was only cut
        // differently by the parser: it is updated, and no duty is sent back for it.
        List<String> texts = sources.stream().map(DefinitionParser.Source::body).filter(Objects::nonNull).toList();
        java.util.function.Predicate<Stored> wordsStillThere = st -> cause == null && st.body() != null
                && texts.stream().anyMatch(t -> QuoteSpan.find(t, st.body()) != null);

        int added = 0;
        Map<Long, String> changed = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        for (DefinitionParser.Definition d : defs) {
            String term = cut(d.term(), 200);
            if (!seen.add(term)) continue;
            String address = cut(address(index, d), 80);
            Stored was = stored.get(term);
            if (was == null) {
                jdbc.update("""
                        insert into defined_term (document_id, term, address, para, clause, body, body_sha, source)
                        values (?, ?, ?, ?, ?, ?, ?, ?)""", documentId, term, address, cut(d.no(), 60), cut(d.clause(), 60), d.text(), d.sha(),
                        d.footnote() ? "footnote" : "paragraph");
                added++;
            } else if (!was.sha().equals(d.sha())) {
                jdbc.update("update defined_term set address = ?, para = ?, clause = ?, body = ?, body_sha = ?, changed_at = now() where id = ?",
                        address, cut(d.no(), 60), cut(d.clause(), 60), d.text(), d.sha(), was.id());
                if (!wordsStillThere.test(was))
                    changed.put(was.id(), "The definition of \"" + term + "\"" + (address == null ? "" : " (" + address + ")") + " changed");
            } else if (!Objects.equals(was.address(), address)) {
                jdbc.update("update defined_term set address = ?, para = ?, clause = ? where id = ?", address, cut(d.no(), 60),
                        cut(d.clause(), 60), was.id());
            }
        }
        Map<Long, String> removed = new LinkedHashMap<>();
        Map<Long, String> sendBack = new LinkedHashMap<>(changed);
        for (Stored s : stored.values()) {
            if (seen.contains(s.term())) continue;
            removed.put(s.id(), "The definition of \"" + s.term() + "\"" + (s.address() == null ? "" : " (" + s.address() + ")")
                    + " is no longer in RBI's text");
            if (!wordsStillThere.test(s)) sendBack.put(s.id(), removed.get(s.id()));
        }
        int reopened = sendBack.isEmpty() ? 0 : reopen(sendBack, cause);
        if (!removed.isEmpty()) named.update("delete from defined_term where id in (:ids)", new MapSqlParameterSource("ids", removed.keySet()));

        List<Long> relink = new ArrayList<>(List.of(documentId));
        relink.addAll(jdbc.queryForList("select from_doc_id from document_link where to_doc_id = ? and relation = 'Changes'", Long.class, documentId));
        int links = 0;
        for (Long id : new LinkedHashSet<>(relink)) links += link(id);
        if (added + changed.size() + removed.size() + reopened > 0)
            log.info("Defined terms of document {}: {} now, {} new, {} changed, {} gone, {} duties sent back", documentId, defs.size(), added,
                    changed.size(), removed.size(), reopened);
        return new Report(seen.size(), added, changed.size(), removed.size(), links, reopened);
    }

    /** The definition's address as readers see it: "Ch I, 3(1)(iv)", "Para 2", or the paragraph's with "footnote". */
    static String address(ParagraphIndex index, DefinitionParser.Definition d) {
        ParagraphIndex.Para p = null;
        for (ParagraphIndex.Para x : index.paragraphs())
            if (Objects.equals(x.no(), d.no()) && Objects.equals(x.chapterCode(), d.chapterCode())) { p = x; break; }
        if (p == null) return d.no() == null ? null : "Para " + d.no();
        String a = index.address(p, d.footnote() ? "" : ClauseSpans.suffix(d.clause()));
        return d.footnote() ? a + " footnote" : a;
    }

    /** Links the live duties of one document to the terms they use, its own and those of the documents it changes. */
    private int link(long documentId) {
        List<Long> termDocs = new ArrayList<>(List.of(documentId));
        termDocs.addAll(jdbc.queryForList("select to_doc_id from document_link where from_doc_id = ? and relation = 'Changes'", Long.class, documentId));
        Map<String, Long> terms = new LinkedHashMap<>();
        named.query("select id, term from defined_term where document_id in (:ids) order by document_id = :own desc, id",
                new MapSqlParameterSource("ids", termDocs).addValue("own", documentId),
                rs -> { terms.putIfAbsent(rs.getString(2), rs.getLong(1)); });
        List<String> codes = new ArrayList<>();
        List<Object[]> rows = new ArrayList<>();
        jdbc.query("select code, quote, plain from obligation where document_id = ? and retired_at is null", rs -> {
            String code = rs.getString(1);
            codes.add(code);
            if (terms.isEmpty()) return;
            for (String t : DefinitionParser.termsUsed(terms.keySet(), rs.getString(2), rs.getString(3))) rows.add(new Object[]{code, terms.get(t)});
        }, documentId);
        if (codes.isEmpty()) return 0;
        named.update("delete from obligation_term where obligation_code in (:codes)", new MapSqlParameterSource("codes", codes));
        if (!rows.isEmpty()) jdbc.batchUpdate("insert into obligation_term (obligation_code, defined_term_id) values (?, ?) on conflict do nothing", rows);
        return rows.size();
    }

    /** Every live duty using these terms back to "to check"; a checked one with a review row. Returns how many were sent back. */
    private int reopen(Map<Long, String> why, String cause) {
        Map<String, List<String>> notesByCode = new LinkedHashMap<>();
        named.query("""
                select ot.obligation_code, ot.defined_term_id from obligation_term ot join obligation o on o.code = ot.obligation_code
                 where ot.defined_term_id in (:ids) and o.retired_at is null order by ot.obligation_code""",
                new MapSqlParameterSource("ids", why.keySet()),
                rs -> { notesByCode.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(why.get(rs.getLong(2))); });
        String actor = cause != null && cause.startsWith("amendment:") ? cause : ACTOR;
        String by = cause != null && cause.startsWith("amendment:") ? " (amendment " + cause.substring("amendment:".length()) + ")"
                : "import".equals(cause) ? " (a new reading of RBI's page)" : "";
        int n = 0;
        Map<Long, ParagraphIndex> indexes = new HashMap<>();
        for (var e : notesByCode.entrySet()) {
            Obligation o = obligations.findByCode(e.getKey()).orElse(null);
            if (o == null || o.retired()) continue;
            boolean checked = o.reviewState == ReviewState.REVIEWED || o.secondCheckPending();
            if (!checked) continue;
            o.markReviewed(false, null, null);
            o.reopenedReason = Obligation.REOPENED_DEFINITION_CHANGED;
            audits.cancelOpen(o.code);
            String note = String.join("; ", new LinkedHashSet<>(e.getValue())) + by + ", so the duty needs checking against it.";
            ParagraphIndex index = indexes.computeIfAbsent(o.document.id, k -> ParagraphIndex.of(o.document));
            recorder.record(o, index, Verdict.REOPEN, Obligation.REOPENED_DEFINITION_CHANGED,
                    note.length() > 1000 ? note.substring(0, 1000) : note, actor, Map.of(), List.of(), null);
            changeLog.reviewed(o, actor, false);
            n++;
        }
        obligations.flush();
        return n;
    }

    /** Reads every document with stored text, or the named ones. */
    public Report refreshAll(List<String> codes) {
        List<Long> ids = codes == null || codes.isEmpty()
                ? jdbc.queryForList("select distinct document_id from paragraph order by 1", Long.class)
                : named.queryForList("select id from document where code in (:codes) order by id", new MapSqlParameterSource("codes", codes), Long.class);
        Report total = Report.NONE;
        for (Long id : ids) {
            try {
                total = total.plus(refresh(id, null));
            } catch (RuntimeException e) {
                log.warn("Reading the defined terms of document {}: {}", id, e.toString());
            }
        }
        return total;
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
