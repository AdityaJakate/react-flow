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
 * register as /api/view, without AI drafts no check has passed: {@link ExportGate#inDigest}). A {@link Run} reads each
 * distinct set of answers' register once.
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

    public DigestComposer(ViewService views, ChangeFeed feed, PublicLinks links, TextReadDates readDates,
                          DocumentStatusService statuses, ObjectMapper json, Clock clock) {
        this.views = views; this.feed = feed; this.links = links; this.readDates = readDates; this.statuses = statuses;
        this.json = json; this.clock = clock;
    }

    /** One weekly run: today's date, the text-read date and each profile's due list, read once. */
    public Run startRun() {
        return new Run(statuses.today(), readDates.latest());
    }

    public final class Run {
        private final LocalDate today;
        private final LocalDate readOn;
        private final Map<JsonNode, Due> dueByProfile = new HashMap<>();

        private Run(LocalDate today, LocalDate readOn) { this.today = today; this.readOn = readOn; }

        /**
         * @param since    changes after this instant count
         * @param lastSent when the last email went, or null for the first: only duties that have come into the window
         *                 since then are new
         */
        public Digest compose(JsonNode profile, Instant since, Instant lastSent) {
            Map<String, Object> answers = answers(profile);
            Due due = dueByProfile.computeIfAbsent(profile, p -> dueSoon(answers));
            List<SiteChangeView> changes = feed.since(since.toString(), ChangeFeed.MAX_LIMIT, answers);
            LocalDate windowEndedAt = lastSent == null ? null : LocalDate.ofInstant(lastSent, clock.getZone()).plusDays(DUE_WINDOW_DAYS);
            int dueNew = (int) due.dates().stream().filter(on -> windowEndedAt == null || on.isAfter(windowEndedAt)).count();
            return new Digest(due.entityTypeName(), today, ChangeGroups.group(changes, links::document),
                    changes.size() >= ChangeFeed.MAX_LIMIT, due.items(), due.more(), dueNew, readOn, links.base(), due.leftOut());
        }

        private Due dueSoon(Map<String, Object> answers) {
            View view = views.view(answers);
            LocalDate last = today.plusDays(DUE_WINDOW_DAYS);
            record Dated(ObligationView o, LocalDate on) {}
            List<Dated> dated = new ArrayList<>();
            int leftOut = 0;
            for (ObligationView o : view.obligations()) {
                LocalDate on = DueText.dueDateOf(DtoMapper.dueRuleOf(o), today);
                if (on == null || on.isBefore(today) || on.isAfter(last)) continue;
                if (ExportGate.inDigest(o.sourceTag().kind())) dated.add(new Dated(o, on));
                else leftOut++;
            }
            dated.sort(Comparator.comparing(Dated::on).thenComparing(d -> d.o().title()));
            List<DueItem> items = dated.stream().limit(MAX_DUE).map(d -> new DueItem(d.on(), d.o().title(), d.o().documentTitle(),
                    d.o().para(), SourceTagText.of(DtoMapper.tag(d.o().sourceTag()), clock.getZone()),
                    links.document(d.o().documentCode()))).toList();
            return new Due(items, Math.max(0, dated.size() - MAX_DUE), dated.stream().map(Dated::on).toList(), view.entityTypeName(), leftOut);
        }
    }

    /** A profile's duties due soon: the first {@link #MAX_DUE} of them, the dates of all, and whose register it is. */
    private record Due(List<DueItem> items, int more, List<LocalDate> dates, String entityTypeName, int leftOut) {}

    private Map<String, Object> answers(JsonNode profile) {
        return json.convertValue(profile, new TypeReference<HashMap<String, Object>>() {});
    }
}
