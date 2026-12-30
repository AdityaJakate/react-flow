package com.eqomply.rbisimplify.digest;

import com.eqomply.rbisimplify.common.PublicLinks;
import com.eqomply.rbisimplify.digest.Digest.DueItem;
import com.eqomply.rbisimplify.document.ChangeFeed;
import com.eqomply.rbisimplify.document.DocumentStatusService;
import com.eqomply.rbisimplify.document.DtoMapper;
import com.eqomply.rbisimplify.document.Dtos.ObligationView;
import com.eqomply.rbisimplify.document.Dtos.SiteChangeView;
import com.eqomply.rbisimplify.document.Dtos.View;
import com.eqomply.rbisimplify.document.TextReadDates;
import com.eqomply.rbisimplify.document.ViewService;
import com.eqomply.rbisimplify.export.ExportGate;
import com.eqomply.rbisimplify.obligation.DueText;
import com.eqomply.rbisimplify.obligation.SourceTagText;
import com.eqomply.rbisimplify.review.DutySentences;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * Works out one reader's week: the register changes since their last email that touch documents applying to them
 * (the site-wide change feed with their answers), and their duties with an exact date in the next 30 days (the same
 * register as /api/view, without AI drafts no check has passed: {@link ExportGate#inDigest}). Documents whose extraction
 * is incomplete (a duty sentence no duty or reason settles yet, {@link DutySentences}) are left out of both. A
 * {@link Run} reads each distinct set of answers' register once.
 */
@Service
public class DigestComposer {
    static final int DUE_WINDOW_DAYS = 30;
    static final int MAX_DUE = 25;

    private final ViewService views;
    private final ChangeFeed feed;
    private final PublicLinks links;
    private final TextReadDates readDates;
    private final DocumentStatusService statuses;
    private final ObjectMapper json;
    private final Clock clock;
    private final DutySentences sentences;
    private final com.eqomply.rbisimplify.successor.SuccessorLines successors;
    static final int MAX_RETIRED = 25;

    public DigestComposer(ViewService views, ChangeFeed feed, PublicLinks links, TextReadDates readDates,
                          DocumentStatusService statuses, ObjectMapper json, Clock clock, DutySentences sentences,
                          com.eqomply.rbisimplify.successor.SuccessorLines successors) {
        this.views = views; this.feed = feed; this.links = links; this.readDates = readDates; this.statuses = statuses;
        this.json = json; this.clock = clock; this.sentences = sentences; this.successors = successors;
    }

    /** One weekly run: today's date, the text-read date, the incomplete documents and each profile's due list, read once. */
    public Run startRun() {
        return new Run(statuses.today(), readDates.latest(), sentences.incompleteDocumentCodes());
    }

    public final class Run {
        private final LocalDate today;
        private final LocalDate readOn;
        private final Set<String> incomplete;
        private final Map<JsonNode, Due> dueByProfile = new HashMap<>();

        private Run(LocalDate today, LocalDate readOn, Set<String> incomplete) {
            this.today = today; this.readOn = readOn; this.incomplete = incomplete;
        }

        /**
         * @param since    changes after this instant count
         * @param lastSent when the last email went, or null for the first: only duties that have come into the window
         *                 since then are new
         */
        public Digest compose(JsonNode profile, Instant since, Instant lastSent) {
            Map<String, Object> answers = answers(profile);
            Due due = dueByProfile.computeIfAbsent(profile, p -> dueSoon(answers));
            List<SiteChangeView> fed = feed.since(since.toString(), ChangeFeed.MAX_LIMIT, answers);
            List<SiteChangeView> changes = fed.stream().filter(c -> !incomplete.contains(c.documentCode())).toList();
            Set<String> leftOut = new TreeSet<>(due.incompleteLeftOut());
            fed.stream().map(SiteChangeView::documentCode).filter(incomplete::contains).forEach(leftOut::add);
            LocalDate windowEndedAt = lastSent == null ? null : LocalDate.ofInstant(lastSent, clock.getZone()).plusDays(DUE_WINDOW_DAYS);
            int dueNew = (int) due.dates().stream().filter(on -> windowEndedAt == null || on.isAfter(windowEndedAt)).count();
            List<Digest.RetiredItem> retired = retired(changes);
            int retiredMore = Math.max(0, retired.size() - MAX_RETIRED);
            return new Digest(due.entityTypeName(), today, ChangeGroups.group(changes, links::document),
                    fed.size() >= ChangeFeed.MAX_LIMIT, due.items(), due.more(), dueNew, readOn, links.base(), due.leftOut(), leftOut.size(),
                    retired.stream().limit(MAX_RETIRED).toList(), retiredMore);
        }

        /** The week's retired duties, each once, with where it went. */
        private List<Digest.RetiredItem> retired(List<SiteChangeView> changes) {
            Map<String, SiteChangeView> byCode = new LinkedHashMap<>();
            for (SiteChangeView c : changes) if ("retired".equals(c.kind())) byCode.putIfAbsent(c.obligationCode(), c);
            if (byCode.isEmpty()) return List.of();
            var lines = successors.forCodes(byCode.keySet());
            var own = successors.ownDocuments(byCode.keySet());
            List<Digest.RetiredItem> out = new ArrayList<>();
            byCode.forEach((code, c) -> {
                String[] doc = own.getOrDefault(code, new String[]{c.documentCode(), c.documentTitle()});
                out.add(new Digest.RetiredItem(c.obligationTitle(), doc[1],
                        com.eqomply.rbisimplify.successor.SuccessorLines.sentence(lines.get(code)), links.document(doc[0])));
            });
            return out;
        }

        private Due dueSoon(Map<String, Object> answers) {
            View view = views.view(answers);
            LocalDate last = today.plusDays(DUE_WINDOW_DAYS);
            record Dated(ObligationView o, LocalDate on) {}
            List<Dated> dated = new ArrayList<>();
            int leftOut = 0;
            Set<String> incompleteLeftOut = new TreeSet<>();
            for (ObligationView o : view.obligations()) {
                LocalDate on = DueText.dueDateOf(DtoMapper.dueRuleOf(o), today);
                if (on == null || on.isBefore(today) || on.isAfter(last)) continue;
                if (incomplete.contains(o.documentCode())) { incompleteLeftOut.add(o.documentCode()); continue; }
                if (ExportGate.inDigest(o.sourceTag().kind())) dated.add(new Dated(o, on));
                else leftOut++;
            }
            dated.sort(Comparator.comparing(Dated::on).thenComparing(d -> d.o().title()));
            List<DueItem> items = dated.stream().limit(MAX_DUE).map(d -> new DueItem(d.on(), d.o().title(), d.o().documentTitle(),
                    d.o().para(), SourceTagText.of(DtoMapper.tag(d.o().sourceTag()), clock.getZone()),
                    links.document(d.o().documentCode()))).toList();
            return new Due(items, Math.max(0, dated.size() - MAX_DUE), dated.stream().map(Dated::on).toList(), view.entityTypeName(), leftOut,
                    incompleteLeftOut);
        }
    }

    /** A profile's duties due soon: the first {@link #MAX_DUE} of them, the dates of all, and whose register it is. */
    private record Due(List<DueItem> items, int more, List<LocalDate> dates, String entityTypeName, int leftOut, Set<String> incompleteLeftOut) {}

    private Map<String, Object> answers(JsonNode profile) {
        return json.convertValue(profile, new TypeReference<HashMap<String, Object>>() {});
    }
}
