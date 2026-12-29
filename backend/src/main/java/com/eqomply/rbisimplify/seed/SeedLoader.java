package com.eqomply.rbisimplify.seed;

import com.eqomply.rbisimplify.admin.AppUser;
import com.eqomply.rbisimplify.admin.AppUserRepository;
import com.eqomply.rbisimplify.document.*;
import com.eqomply.rbisimplify.entitytype.EntityType;
import com.eqomply.rbisimplify.entitytype.EntityTypeRepository;
import com.eqomply.rbisimplify.ingest.FeedSource;
import com.eqomply.rbisimplify.ingest.FeedSourceRepository;
import com.eqomply.rbisimplify.common.RbiDates;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.ObligationChangeLog;
import com.eqomply.rbisimplify.obligation.ObligationRepository;
import com.eqomply.rbisimplify.obligation.ReviewState;
import com.eqomply.rbisimplify.penalty.Penalty;
import com.eqomply.rbisimplify.penalty.PenaltyRepository;
import com.eqomply.rbisimplify.regulator.Regulator;
import com.eqomply.rbisimplify.regulator.RegulatorRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * Loads seed packs (one JSON file per regulator and entity type) into an empty database,
 * registers the configured RSS feeds and creates the first editor login.
 */
@Component
@Order(10)
public class SeedLoader implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(SeedLoader.class);
    static final String SEED_ACTOR = "seed";

    private final ObjectMapper mapper;
    private final RegulatorRepository regulators;
    private final EntityTypeRepository entityTypes;
    private final DocumentRepository documents;
    private final DocumentLinkRepository links;
    private final ComparisonRepository comparisons;
    private final ObligationRepository obligations;
    private final PenaltyRepository penalties;
    private final FeedSourceRepository feeds;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final IngestProperties ingest;
    private final ObligationChangeLog changeLog;
    /** Gives seeded paragraphs their first version; null in tests that build the loader by hand. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    com.eqomply.rbisimplify.document.ParagraphVersions paragraphVersions;

    @Value("${app.seed.enabled:true}") boolean enabled;
    @Value("${app.seed.files}") String files;
    @Value("${app.admin.username}") String adminUser;
    @Value("${app.admin.password:}") String adminPassword;

    public SeedLoader(ObjectMapper mapper, RegulatorRepository regulators, EntityTypeRepository entityTypes,
                      DocumentRepository documents, DocumentLinkRepository links, ComparisonRepository comparisons,
                      ObligationRepository obligations, PenaltyRepository penalties, FeedSourceRepository feeds,
                      AppUserRepository users, PasswordEncoder encoder, IngestProperties ingest, ObligationChangeLog changeLog) {
        this.mapper = mapper; this.regulators = regulators; this.entityTypes = entityTypes; this.documents = documents;
        this.links = links; this.comparisons = comparisons; this.obligations = obligations; this.penalties = penalties;
        this.feeds = feeds; this.users = users; this.encoder = encoder; this.ingest = ingest; this.changeLog = changeLog;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws Exception {
        if (enabled) {
            for (Resource r : new PathMatchingResourcePatternResolver().getResources(files)) {
                try (InputStream in = r.getInputStream()) {
                    JsonNode pack = mapper.readTree(in);
                    if (alreadyLoaded(pack)) continue;
                    load(pack);
                    if (paragraphVersions != null) { documents.flush(); paragraphVersions.ensure(null); }
                    log.info("Loaded seed pack {}", r.getFilename());
                }
            }
        }
        Regulator rbi = regulators.findByCode("RBI").orElse(null);
        if (rbi != null) {
            for (IngestProperties.Feed f : ingest.getFeeds()) {
                if (feeds.findByUrl(f.getUrl()).isEmpty()) {
                    FeedSource fs = new FeedSource();
                    fs.regulator = rbi; fs.name = f.getName(); fs.url = f.getUrl();
                    feeds.save(fs);
                }
            }
        }
        if (users.count() == 0) {
            if (adminPassword == null || adminPassword.isBlank()) {
                log.warn("No editor login yet. Set ADMIN_PASSWORD to create one.");
            } else {
                AppUser u = new AppUser();
                u.username = adminUser; u.passwordHash = encoder.encode(adminPassword); u.role = "ADMIN";
                users.save(u);
                log.info("Created editor login {}", adminUser);
            }
        }
    }

    void load(JsonNode pack) {
        JsonNode rj = pack.get("regulator");
        Regulator reg = regulators.findByCode(rj.get("code").asText()).orElseGet(() -> {
            Regulator r = new Regulator();
            r.code = rj.get("code").asText(); r.name = rj.get("name").asText(); r.website = text(rj, "website");
            return regulators.save(r);
        });
        int sort = (int) entityTypes.count();
        for (JsonNode t : pack.path("entityTypes")) {
            // A type may already exist from a catalogue migration: keep its place and fill in what the pack adds.
            EntityType e = entityTypes.findByCode(t.get("code").asText()).orElse(null);
            if (e == null) {
                e = new EntityType();
                e.regulator = reg; e.code = t.get("code").asText(); e.sortOrder = sort++;
                e.attributeSchema = mapper.createObjectNode().set("fields", mapper.createArrayNode());
            }
            e.name = t.get("name").asText();
            if (t.hasNonNull("description")) e.description = t.get("description").asText();
            e.loaded = e.loaded || t.path("loaded").asBoolean(false);
            if (t.has("attributeSchema")) e.attributeSchema = t.get("attributeSchema");
            entityTypes.save(e);
        }
        Map<String, Document> byCode = new HashMap<>();
        for (JsonNode j : pack.path("documents")) {
            // A catalogue row for the same regulator document is filled in rather than duplicated.
            String externalId = externalId(text(j, "sourceUrl"));
            Document d = externalId == null ? null : documents.findByRegulatorAndExternalId(reg, externalId).orElse(null);
            if (d == null) d = new Document();
            d.externalId = externalId;
            d.regulator = reg; d.code = j.get("code").asText(); d.docType = j.get("type").asText();
            d.title = j.get("title").asText(); d.shortTitle = text(j, "shortTitle"); d.refNo = text(j, "refNo");
            d.issuedOn = LocalDate.parse(j.get("issuedOn").asText()); d.effectiveText = text(j, "effectiveText");
            d.status = text(j, "status"); d.addressee = text(j, "addressee"); d.line = text(j, "line");
            d.preamble = text(j, "preamble"); d.sourceUrl = text(j, "sourceUrl"); d.actionLabel = text(j, "actionLabel");
            d.summary = strings(j.get("summary")); d.todos = strings(j.get("todos"));
            d.applicability = j.hasNonNull("applicability") ? j.get("applicability") : null;
            d.reason = text(j, "reason"); d.notReason = text(j, "notReason");
            d.effectiveOn = j.hasNonNull("effectiveOn") ? LocalDate.parse(j.get("effectiveOn").asText())
                    : RbiDates.effectiveOn(d.docType, d.effectiveText, d.issuedOn);
            d.updatedAsOnDate = RbiDates.updatedAsOn(d.updatedAsOn, d.status);
            d.endKind = j.hasNonNull("endKind") ? EndKind.fromDb(j.get("endKind").asText()) : null;
            d.endedOn = j.hasNonNull("endedOn") ? LocalDate.parse(j.get("endedOn").asText()) : null;
            d.endedNote = text(j, "endedNote"); d.endedSourceUrl = text(j, "endedSourceUrl");
            if (j.hasNonNull("deadline")) {
                d.deadlineOn = LocalDate.parse(j.get("deadline").get("on").asText());
                d.deadlineWhat = text(j.get("deadline"), "what");
            }
            d.versions.clear(); d.chapters.clear();
            int vs = 0;
            for (JsonNode v : j.path("versions")) {
                DocumentVersion dv = new DocumentVersion();
                dv.document = d; dv.label = text(v, "label"); dv.dated = text(v, "dated"); dv.note = text(v, "note");
                dv.current = v.path("current").asBoolean(); dv.sortOrder = vs++;
                d.versions.add(dv);
            }
            int cs = 0;
            for (JsonNode c : j.path("chapters")) {
                Chapter ch = new Chapter();
                ch.document = d; ch.code = text(c, "code"); ch.name = text(c, "name"); ch.ruleLabel = text(c, "ruleLabel");
                ch.applicability = c.hasNonNull("applicability") ? c.get("applicability") : null; ch.sortOrder = cs++;
                int ps = 0;
                for (JsonNode p : c.path("paragraphs")) {
                    Paragraph para = new Paragraph();
                    para.chapter = ch; para.document = d; para.no = text(p, "no"); para.heading = text(p, "heading");
                    para.body = text(p, "text"); para.plain = text(p, "plain"); para.note = text(p, "note");
                    para.history = p.path("history"); para.refs = strings(p.get("refs"));
                    para.changeLabel = text(p, "changeLabel"); para.sortOrder = ps++;
                    ch.paragraphs.add(para);
                }
                d.chapters.add(ch);
            }
            byCode.put(d.code, documents.save(d));
        }
        for (JsonNode j : pack.path("documents")) {
            Document from = byCode.get(j.get("code").asText());
            if (j.hasNonNull("endedByCode")) from.endedBy = byCode.get(j.get("endedByCode").asText());
            int ls = 0;
            for (JsonNode l : j.path("links")) {
                Document to = byCode.get(l.get("targetCode").asText());
                if (to == null) continue;
                DocumentLink dl = new DocumentLink();
                dl.from = from; dl.to = to; dl.relation = l.get("relation").asText(); dl.sortOrder = ls++;
                links.save(dl);
            }
            JsonNode cj = j.get("comparison");
            if (cj != null && !cj.isNull()) {
                Comparison c = new Comparison();
                c.document = from; c.oldLabel = text(cj, "oldLabel"); c.newLabel = text(cj, "newLabel"); c.line = text(cj, "line");
                int rs = 0;
                for (JsonNode r : cj.path("rows")) {
                    ComparisonRow row = new ComparisonRow();
                    row.comparison = c; row.para = text(r, "para"); row.kind = text(r, "kind");
                    row.oldText = text(r, "oldText"); row.newText = text(r, "newText"); row.note = text(r, "note"); row.sortOrder = rs++;
                    c.rows.add(row);
                }
                comparisons.save(c);
            }
        }
        int os = 0;
        for (JsonNode o : pack.path("obligations")) {
            Obligation ob = new Obligation();
            ob.code = o.get("code").asText(); ob.document = byCode.get(o.get("documentCode").asText());
            if (ob.document == null) continue;
            ob.para = text(o, "para"); ob.title = o.get("title").asText(); ob.plain = text(o, "plain"); ob.quote = text(o, "quote");
            ob.steps = strings(o.get("steps"));
            ob.dueOn = o.hasNonNull("dueOn") ? LocalDate.parse(o.get("dueOn").asText()) : null;
            ob.applicability = o.hasNonNull("applicability") ? o.get("applicability") : null; ob.sortOrder = os++;
            // A person wrote it, so it counts as reviewed by an editor.
            ob.reviewState = ReviewState.REVIEWED;
            obligations.save(ob);
            changeLog.added(ob, ob.document, SEED_ACTOR);
        }
        for (Document d : byCode.values()) changeLog.retireForEndedDocument(d, SEED_ACTOR);
        for (JsonNode p : pack.path("penalties")) {
            Penalty pe = new Penalty();
            pe.code = p.get("code").asText(); pe.regulator = reg;
            pe.orderDate = LocalDate.parse(p.get("orderDate").asText());
            pe.pressDate = p.hasNonNull("pressDate") ? LocalDate.parse(p.get("pressDate").asText()) : null;
            pe.pressUrl = text(p, "pressUrl"); pe.entityName = p.get("entityName").asText();
            pe.amountLakh = p.hasNonNull("amountLakh") ? new BigDecimal(p.get("amountLakh").asText()) : null;
            pe.finding = text(p, "finding");
            pe.document = p.hasNonNull("documentCode") ? byCode.get(p.get("documentCode").asText()) : null;
            pe.para = text(p, "para"); pe.ruleNote = text(p, "ruleNote"); pe.steps = strings(p.get("steps"));
            penalties.save(pe);
        }
    }

    private boolean alreadyLoaded(JsonNode pack) {
        for (JsonNode j : pack.path("documents")) return documents.existsByCode(j.get("code").asText());
        return true;
    }

    private static final java.util.regex.Pattern MD_ID = java.util.regex.Pattern.compile(
            "(?i)(?:BS_ViewMasDirections|NotificationUser|BS_CircularIndexDisplay)\\.aspx\\?.*\\bid=(\\d+)");

    /**
     * RBI's id for a Master Direction or a notification, read from its link. RBI numbers both in one series, so a
     * catalogue row with that id is the same document. Other links have no catalogue id.
     */
    static String externalId(String url) {
        if (url == null) return null;
        java.util.regex.Matcher m = MD_ID.matcher(url);
        return m.find() ? m.group(1) : null;
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n == null ? null : n.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }

    private static List<String> strings(JsonNode arr) {
        List<String> out = new ArrayList<>();
        if (arr != null) arr.forEach(x -> out.add(x.asText()));
        return out;
    }
}
