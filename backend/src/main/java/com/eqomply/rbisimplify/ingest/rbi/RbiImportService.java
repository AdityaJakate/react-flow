package com.eqomply.rbisimplify.ingest.rbi;

import com.eqomply.rbisimplify.common.RbiDates;
import com.eqomply.rbisimplify.document.Chapter;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentLink;
import com.eqomply.rbisimplify.document.DocumentLinkRepository;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.document.Paragraph;
import com.eqomply.rbisimplify.regulator.Regulator;
import com.eqomply.rbisimplify.regulator.RegulatorRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Reads RBI's own web pages into the database: the full text of each catalogue document, split into chapters and
 * paragraphs, a summary made of RBI's own sentences, and new notifications and circulars as RBI publishes them.
 * It runs on the server, at a slow pace, and never rewrites RBI's wording.
 */
@Service
public class RbiImportService {
    private static final Logger log = LoggerFactory.getLogger(RbiImportService.class);
    static final String CURSOR = "rbi-notification-id";
    static final String NOBODY_YET = "RBI's page doesn't say who this covers in a way we could read. Check the text on RBI's page.";

    private final DocumentRepository documents;
    private final DocumentLinkRepository links;
    private final RegulatorRepository regulators;
    private final RbiImportProperties props;
    private final TransactionTemplate tx;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json = new ObjectMapper();
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile Map<String, Object> lastRun = Map.of();
    private final RbiPageFetcher fetcher;
    private final List<RbiImportStep> steps;

    /** Without extra steps, reading with its own fetcher: for tests that use only the store and address helpers. */
    public RbiImportService(DocumentRepository documents, DocumentLinkRepository links, RegulatorRepository regulators,
                            RbiImportProperties props, TransactionTemplate tx, JdbcTemplate jdbc) {
        this(documents, links, regulators, props, tx, jdbc, new RbiPageFetcher(props), List.of());
    }

    @Autowired
    public RbiImportService(DocumentRepository documents, DocumentLinkRepository links, RegulatorRepository regulators,
                            RbiImportProperties props, TransactionTemplate tx, JdbcTemplate jdbc,
                            RbiPageFetcher fetcher, List<RbiImportStep> steps) {
        this.documents = documents; this.links = links; this.regulators = regulators;
        this.props = props; this.tx = tx; this.jdbc = jdbc; this.fetcher = fetcher; this.steps = List.copyOf(steps);
    }

    /** Older class names read in who a document covers; none until the alias table's reader is set. */
    private volatile java.util.function.Supplier<com.eqomply.rbisimplify.entitytype.EntityClassAliases> aliases =
            () -> com.eqomply.rbisimplify.entitytype.EntityClassAliases.NONE;

    @Autowired(required = false)
    public void setAliases(com.eqomply.rbisimplify.entitytype.EntityClassAliasRepository repository) {
        if (repository != null) this.aliases = repository::load;
    }

    /** Keeps RBI's text in versions; none in tests that build the service by hand (then stored text is kept as before). */
    private volatile com.eqomply.rbisimplify.versions.TextReread reread;
    private volatile com.eqomply.rbisimplify.document.ParagraphVersions paragraphVersions;
    private volatile com.eqomply.rbisimplify.versions.CurrentText currentText;

    @Autowired(required = false)
    public void setTextVersions(com.eqomply.rbisimplify.versions.TextReread reread, com.eqomply.rbisimplify.document.ParagraphVersions versions,
                                com.eqomply.rbisimplify.versions.CurrentText current) {
        this.reread = reread; this.paragraphVersions = versions; this.currentText = current;
    }

    /** After a document's text is stored and committed: its first versions, and today's text for its duties to follow. */
    private void afterStore(Long id) {
        if (id == null || paragraphVersions == null) return;
        try {
            tx.executeWithoutResult(s -> paragraphVersions.ensure(id));
            if (currentText != null) currentText.sync(id);
        } catch (RuntimeException e) {
            log.warn("Keeping versions of document {}'s text failed: {}", id, e.toString());
        }
    }

    /** Reads the annexes a page links as PDFs (E2); none in tests that build the service by hand. */
    private volatile AnnexPdfs annexes;

    @Autowired(required = false)
    public void setAnnexes(AnnexPdfs annexes) { this.annexes = annexes; }

    /**
     * After a document's text is stored: its annex PDFs not read yet, then versions for their paragraphs. Never fails the
     * import; adds what it did to {@code counts} (annexesLoaded, annexesFailed).
     */
    private void readAnnexes(Long id, RbiPageParser.Page page, Map<String, Object> counts) throws InterruptedException {
        if (id == null || annexes == null) return;
        AnnexPdfs.Report r;
        try {
            r = annexes.read(id, page);
        } catch (RuntimeException e) {
            log.warn("Annexes of document {} could not be read: {}", id, e.toString());
            counts.merge("annexesFailed", 1, (a, b) -> (Integer) a + (Integer) b);
            return;
        }
        if (r.links() == 0) return;
        counts.merge("annexesLoaded", r.loaded(), (a, b) -> (Integer) a + (Integer) b);
        counts.merge("annexesFailed", r.failed(), (a, b) -> (Integer) a + (Integer) b);
        if (r.loaded() > 0) afterStore(id);
        fetcher.pause();
    }

    /** For tests: read with these older class names. */
    public void useAliases(com.eqomply.rbisimplify.entitytype.EntityClassAliases a) {
        this.aliases = () -> a;
    }

    /** One run on the calling thread. The schedule and the admin buttons start it through the jobs package. */
    public Map<String, Object> runAll() {
        if (!running.compareAndSet(false, true)) return Map.of("skipped", "a run is already going");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("startedAt", Instant.now().toString());
        try {
            result.put("text", importText(props.getMaxDocumentsPerRun()));
            result.put("notifications", discoverNotifications(props.getMaxNotificationPagesPerRun()));
        } catch (Exception e) {
            log.warn("RBI import stopped: {}", e.toString());
            result.put("error", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
        try {
            runSteps(result);
        } finally {
            result.put("finishedAt", Instant.now().toString());
            lastRun = result;
            running.set(false);
        }
        return result;
    }

    /** The extra steps after the document pass, each in turn; one that fails never stops the next. */
    private void runSteps(Map<String, Object> result) {
        for (RbiImportStep step : steps) {
            try {
                result.put(step.key(), step.run());
            } catch (RuntimeException e) {
                log.warn("RBI import step {} failed: {}", step.key(), e.toString());
                result.put(step.key(), Map.of("error", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            }
        }
    }

    public Map<String, Object> status() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("running", running.get());
        s.put("enabled", props.isEnabled());
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbc.query("select coalesce(d.text_status, 'Not read yet') s, count(*) n from document d join regulator r on r.id = d.regulator_id "
                + "where r.code = 'RBI' and d.external_id is not null group by 1 order by 1",
                rs -> { counts.put(rs.getString("s"), rs.getLong("n")); });
        s.put("documents", counts);
        s.put("nextNotificationId", cursor());
        s.put("lastRun", lastRun);
        for (RbiImportStep step : steps) s.put(step.key(), step.status());
        return s;
    }

    /** Reads the full text for documents that don't have it yet. Stops early when RBI can't be reached. */
    Map<String, Object> importText(int limit) throws InterruptedException {
        List<Long> ids = documents.findIdsWithoutText(PageRequest.of(0, limit));
        int loaded = 0, kept = 0, empty = 0, failed = 0, failedInARow = 0;
        Map<String, Object> annexCounts = new LinkedHashMap<>();
        for (Long id : ids) {
            String url = tx.execute(s -> documents.findById(id).map(RbiImportService.this::pageUrl).orElse(null));
            if (url == null) continue;
            try {
                RbiPageParser.Page page = RbiPageParser.parse(fetch(url), url);
                String outcome = tx.execute(s -> store(documents.findById(id).orElseThrow(), page));
                afterStore(id);
                if ("Loaded".equals(outcome)) { loaded++; readAnnexes(id, page, annexCounts); }
                else if ("No text on page".equals(outcome)) empty++; else kept++;
                failedInARow = 0;
            } catch (Exception e) {
                failed++; failedInARow++;
                String why = trim(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), 300);
                log.warn("RBI text for document {} failed: {}", id, why);
                tx.executeWithoutResult(s -> documents.findById(id).ifPresent(d -> {
                    d.textStatus = "Failed"; d.textFetchedAt = Instant.now(); d.textError = why;
                }));
                if (failedInARow >= 5) {
                    Map<String, Object> r = counts(ids.size(), loaded, kept, empty, failed);
                    r.putAll(annexCounts);
                    r.put("stopped", "RBI's site could not be reached 5 times in a row: " + why);
                    return r;
                }
            }
            fetcher.pause();
        }
        Map<String, Object> r = counts(ids.size(), loaded, kept, empty, failed);
        r.putAll(annexCounts);
        return r;
    }

    private static Map<String, Object> counts(int asked, int loaded, int kept, int empty, int failed) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("asked", asked); r.put("loaded", loaded); r.put("keptEditorText", kept); r.put("noText", empty); r.put("failed", failed);
        return r;
    }

    /** Walks RBI's notification ids upwards from where the last run stopped, adding each new notification with its text. */
    Map<String, Object> discoverNotifications(int maxPages) throws InterruptedException {
        Regulator rbi = regulators.findByCode("RBI").orElseThrow();
        long id = cursor();
        long lastFound = id - 1;
        int tried = 0, added = 0, misses = 0, failedInARow = 0;
        while (tried < maxPages && misses < props.getStopAfterMisses()) {
            String ext = Long.toString(id);
            if (documents.findByRegulatorAndExternalId(rbi, ext).isPresent()) { lastFound = id; misses = 0; id++; continue; }
            String url = fetcher.pageUrl("NotificationUser.aspx?Id=" + id + "&Mode=0");
            tried++;
            try {
                RbiPageParser.Page page = RbiPageParser.parse(fetch(url), url);
                failedInARow = 0;
                if (page.title() == null || page.title().isBlank() || page.issuedOn() == null) { misses++; }
                else {
                    misses = 0; lastFound = id;
                    final long thisId = id;
                    Long saved = tx.execute(s -> { Document n = newNotification(rbi, thisId, url, page); store(n, page); return n.id; });
                    afterStore(saved);
                    readAnnexes(saved, page, new LinkedHashMap<>());
                    added++;
                }
            } catch (Exception e) {
                if (++failedInARow >= 5) {
                    setCursor(lastFound + 1);
                    return Map.of("tried", tried, "added", added, "stopped", "RBI's site could not be reached: " + trim(String.valueOf(e.getMessage()), 200));
                }
                misses++;
            }
            id++;
            fetcher.pause();
        }
        setCursor(lastFound + 1);
        return Map.of("tried", tried, "added", added, "nextId", lastFound + 1);
    }

    Document newNotification(Regulator rbi, long id, String url, RbiPageParser.Page page) {
        Document d = new Document();
        d.regulator = rbi;
        d.code = "nt-" + id;
        d.externalId = Long.toString(id);
        d.title = trim(page.title(), 500);
        d.shortTitle = trim(page.title(), 200);
        d.docType = docType(page.title());
        d.issuedOn = page.issuedOn();
        d.refNo = trim(page.refNo(), 300);
        d.status = "Issued by RBI";
        d.effectiveOn = RbiDates.effectiveOn(d.docType, null, d.issuedOn);
        d.sourceUrl = url;
        d.applicability = nobody();
        d.applicabilityFrom = "pending";
        d.notReason = NOBODY_YET;
        d.published = true;
        return documents.save(d);
    }

    static String docType(String title) {
        String t = title.toLowerCase(Locale.ROOT);
        if (t.startsWith("master circular")) return "Master Circular";
        if (t.contains("draft")) return "Draft";
        if (t.contains("amendment") || t.contains("amended")) return "Amendment";
        // A notice that withdraws or repeals something is still a notification: what it ends is shown on that document.
        if (t.contains("withdraw") || t.contains("repeal")) return "Notification";
        return "Circular";
    }

    /** Saves what the page holds. Text an editor already wrote is kept, and so is a summary someone wrote. */
    public String store(Document d, RbiPageParser.Page page) {
        if (d.refNo == null && page.refNo() != null) d.refNo = trim(page.refNo(), 300);
        if (d.issuedOn == null && page.issuedOn() != null) d.issuedOn = page.issuedOn();
        if (d.addressee == null && page.addressee() != null) d.addressee = trim(page.addressee(), 300);
        if (d.effectiveText == null) {
            String start = RbiTextFacts.startSentence(page);
            if (start != null) {
                d.effectiveText = trim(start, 200);
                // "These Directions shall come into effect from April 1, 2027." gives the date it comes into force.
                if (!"Draft".equals(d.docType)) RbiDates.firstDate(start).ifPresent(on -> d.effectiveOn = on);
            }
        }
        if (d.effectiveOn == null) d.effectiveOn = RbiDates.effectiveOn(d.docType, d.effectiveText, d.issuedOn);
        if ("pending".equals(d.applicabilityFrom)) setCoverFromText(d, page);
        linkRefs(d, page);
        d.textFetchedAt = Instant.now();
        d.textError = null;

        if (!d.chapters.isEmpty()) {
            // RBI's own text read again: what changed becomes a new version; RBI's earlier words stay.
            if (reread != null && d.id != null && reread.rbiText(d.id)) {
                reread.apply(d, page, pageUrl(d));
                d.textStatus = "Loaded";
                return d.textStatus;
            }
            d.textStatus = "Kept editor text";
            return d.textStatus;
        }
        if (page.paragraphCount() == 0) {
            if (d.preamble == null && page.preamble() != null) d.preamble = page.preamble();
            d.textStatus = "No text on page";
            return d.textStatus;
        }
        if (d.preamble == null) d.preamble = page.preamble();
        int ci = 0;
        for (RbiPageParser.Chapter pc : page.chapters()) {
            Chapter c = new Chapter();
            c.document = d; c.code = "c" + (++ci); c.name = trim(pc.name(), 300); c.sortOrder = ci;
            int pi = 0;
            for (RbiPageParser.Para pp : pc.paragraphs()) {
                Paragraph p = new Paragraph();
                p.chapter = c; p.document = d; p.sortOrder = ++pi;
                p.no = trim(pp.no(), 60);
                p.heading = trim(pp.heading(), 300);
                p.body = pp.body();
                p.history = json.createArrayNode();
                List<String> refs = new ArrayList<>();
                for (RbiPageParser.Ref r : pp.refs()) if (r.title() != null && !refs.contains(r.title())) refs.add(r.title());
                p.refs = refs;
                c.paragraphs.add(p);
            }
            d.chapters.add(c);
        }
        if (d.summary == null || d.summary.isEmpty()) {
            d.summary = new ArrayList<>(RbiTextFacts.summary(page));
            d.summaryKind = "extract";
        }
        d.textStatus = "Loaded";
        return d.textStatus;
    }

    /**
     * Reads RBI's page again for these documents (job reread-rbi-text): a paragraph whose words differ gets a new
     * version, RBI's earlier text stays. Only documents whose text came from RBI; at most 50.
     *
     * @throws IllegalArgumentException for more than 50 codes or an unknown one (a 400)
     */
    public Map<String, Object> reread(List<String> codes) throws InterruptedException {
        if (codes.size() > 50) throw new IllegalArgumentException("Read at most 50 documents again at once.");
        if (reread == null) throw new IllegalStateException("Text versions are not set up on this server.");
        int read = 0, changed = 0, added = 0, missing = 0, behind = 0, notRbi = 0, failed = 0;
        List<String> errors = new ArrayList<>();
        Map<String, Object> annexCounts = new LinkedHashMap<>();
        for (String code : codes) {
            Document found = tx.execute(s -> documents.findByCode(code).orElse(null));
            if (found == null) throw new IllegalArgumentException("No document " + code + ".");
            long id = found.id;
            if (!reread.rbiText(id)) { notRbi++; continue; }
            String url = tx.execute(s -> pageUrl(documents.findById(id).orElseThrow()));
            try {
                RbiPageParser.Page page = RbiPageParser.parse(fetch(url), url);
                if (page.paragraphCount() == 0) { failed++; errors.add(code + ": no text on RBI's page"); continue; }
                com.eqomply.rbisimplify.versions.TextReread.Result r = tx.execute(s -> {
                    Document d = documents.findById(id).orElseThrow();
                    com.eqomply.rbisimplify.versions.TextReread.Result x = reread.apply(d, page, url);
                    d.textFetchedAt = Instant.now(); d.textError = null; d.textStatus = "Loaded";
                    return x;
                });
                afterStore(id);
                read++; changed += r.changed(); added += r.added(); missing += r.missingOnPage(); behind += r.pageBehind();
                readAnnexes(id, page, annexCounts);
            } catch (Exception e) {
                failed++;
                errors.add(code + ": " + trim(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), 200));
            }
            fetcher.pause();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("documents", codes.size()); out.put("read", read); out.put("paragraphsChanged", changed); out.put("paragraphsAdded", added);
        out.put("missingOnPage", missing); out.put("pageBehind", behind); out.put("notRbiText", notRbi); out.put("failed", failed);
        out.putAll(annexCounts);
        if (!errors.isEmpty()) out.put("errors", errors);
        return out;
    }

    void setCoverFromText(Document d, RbiPageParser.Page page) {
        String sentence = RbiTextFacts.coverSentence(page);
        RbiTextFacts.CoverTypes cover = RbiTextFacts.coverTypes(sentence, aliases.get());
        if (cover == null) return;
        ObjectNode typeRule = json.createObjectNode();
        typeRule.put("attr", "entityType");
        ArrayNode in = typeRule.putArray("in");
        cover.types().forEach(in::add);
        ObjectNode rule = typeRule;
        if (!cover.layers().isEmpty() || !cover.nbfcTypes().isEmpty()) {
            rule = json.createObjectNode();
            ArrayNode all = rule.putArray("all");
            all.add(typeRule);
            if (!cover.layers().isEmpty()) {
                ObjectNode l = all.addObject().put("attr", "layer");
                cover.layers().forEach(l.putArray("in")::add);
            }
            if (!cover.nbfcTypes().isEmpty()) {
                ObjectNode t = all.addObject().put("attr", "nbfcType");
                cover.nbfcTypes().forEach(t.putArray("in")::add);
            }
        }
        d.applicability = rule;
        String quote = trim(cover.evidence(), 400);
        String classes = cover.classes() == null || cover.classes().isEmpty() ? "" : " Older classes: " + cover.classes().notes();
        d.reason = trim("Read from RBI's text: \"" + quote + "\"" + classes, 2000);
        d.notReason = "RBI's text names other entities: \"" + quote + "\"";
        d.applicabilityFrom = "text";
    }

    /**
     * Links the document to the RBI documents its text points to. An amendment that points to a Master Direction
     * "Changes" it; anything else "Refers to" it. An amendment that still has nobody set, and changes exactly one
     * Master Direction, covers the same entities as that direction; the reason says so.
     */
    void linkRefs(Document d, RbiPageParser.Page page) {
        if (d.id == null) return;
        boolean amendment = "Amendment".equals(d.docType);
        java.util.Set<Document> changed = new java.util.LinkedHashSet<>();
        for (RbiPageParser.Ref r : page.refs()) {
            if (r.externalId() == null || r.externalId().equals(d.externalId)) continue;
            documents.findByRegulatorAndExternalId(d.regulator, r.externalId()).ifPresent(to -> {
                boolean changes = amendment && "Master Direction".equals(to.docType);
                if (changes) changed.add(to);
                if (!links.existsByFromAndTo(d, to) && !links.existsByFromAndTo(to, d)) {
                    DocumentLink l = new DocumentLink();
                    l.from = d; l.to = to; l.relation = changes ? "Changes" : "Refers to";
                    links.save(l);
                }
            });
        }
        if ("pending".equals(d.applicabilityFrom) && changed.size() == 1) {
            Document to = changed.iterator().next();
            if (to.applicability != null && to.applicabilityFrom == null) {
                d.applicability = to.applicability.deepCopy();
                d.reason = "It changes " + to.title + ", and RBI lists that direction for you.";
                d.notReason = "It changes " + to.title + ", which RBI lists for other entities.";
                d.applicabilityFrom = "amended";
            }
        }
    }

    /** The RBI page for a document, on the configured base address (RBI's own site unless set otherwise). */
    String pageUrl(Document d) {
        if (d.sourceUrl != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)/scripts/([^/]+\\.aspx\\?.*)$").matcher(d.sourceUrl);
            if (m.find()) return props.getBaseUrl() + m.group(1);
        }
        String id = d.externalId;
        if ("Master Direction".equals(d.docType)) return props.getBaseUrl() + "BS_ViewMasDirections.aspx?id=" + id;
        if ("Master Circular".equals(d.docType)) return props.getBaseUrl() + "BS_ViewMasterCirculars.aspx?Id=" + id + "&Mode=0";
        return props.getBaseUrl() + "NotificationUser.aspx?Id=" + id + "&Mode=0";
    }

    String fetch(String url) throws Exception { return fetcher.fetch(url); }

    private ObjectNode nobody() {
        ObjectNode rule = json.createObjectNode();
        rule.put("attr", "entityType");
        rule.putArray("in");
        return rule;
    }

    long cursor() {
        List<Long> v = jdbc.queryForList("select value from import_cursor where name = ?", Long.class, CURSOR);
        return v.isEmpty() ? props.getNotificationsFromId() : v.get(0);
    }

    void setCursor(long value) {
        jdbc.update("insert into import_cursor(name, value) values (?, ?) on conflict (name) do update set value = excluded.value", CURSOR, value);
    }

    static String trim(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
