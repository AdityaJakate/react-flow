package com.eqomply.rbisimplify.howitworks;

import com.eqomply.rbisimplify.crosswalk.CrosswalkBackfill;
import com.eqomply.rbisimplify.digest.DigestJob;
import com.eqomply.rbisimplify.digest.DigestSettings;
import com.eqomply.rbisimplify.faq.FaqLinkBackfill;
import com.eqomply.rbisimplify.howitworks.HowItWorks.Kind;
import com.eqomply.rbisimplify.howitworks.HowItWorks.Step;
import com.eqomply.rbisimplify.jobs.JobResult.Outcome;
import com.eqomply.rbisimplify.jobs.JobRun;
import com.eqomply.rbisimplify.jobs.Schedules;
import com.eqomply.rbisimplify.obligation.ClassificationBackfill;
import com.eqomply.rbisimplify.obligation.TrustBackfill;
import com.eqomply.rbisimplify.returns.ReturnLinkBackfill;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * The steps of the flow that are not scheduled jobs: the morning backfills that run on their own timers, an editor's
 * review, publishing, the weekly email and what readers send. Schedules come from the same placeholders the
 * backfills' own @Scheduled use, and last runs from their own reports, so this page reads what the server does.
 */
@Component
class FixedSteps {
    static final String TRUST_CHECK = "trust-check";
    static final String SORTING = "sorting";
    static final String CROSSWALK = "crosswalk";
    static final String RETURN_LINKS = "return-links";
    static final String FAQ_LINKS = "faq-links";
    static final String EDITOR_REVIEW = "editor-review";
    static final String PUBLISHING = "publishing";
    static final String WEEKLY_EMAIL = "weekly-email";
    static final String READERS = "readers";

    private final Environment env;
    private final Clock clock;
    private final TrustBackfill trust;
    private final ClassificationBackfill classification;
    private final CrosswalkBackfill crosswalk;
    private final ReturnLinkBackfill returnLinks;
    private final FaqLinkBackfill faqLinks;
    private final DigestJob digest;
    private final DigestSettings digestSettings;

    FixedSteps(Environment env, Clock clock, TrustBackfill trust, ClassificationBackfill classification, CrosswalkBackfill crosswalk,
               ReturnLinkBackfill returnLinks, FaqLinkBackfill faqLinks, DigestJob digest, DigestSettings digestSettings) {
        this.env = env; this.clock = clock; this.trust = trust; this.classification = classification; this.crosswalk = crosswalk;
        this.returnLinks = returnLinks; this.faqLinks = faqLinks; this.digest = digest; this.digestSettings = digestSettings;
    }

    /** Every fixed step by id. */
    Map<String, Step> all() {
        return Map.of(TRUST_CHECK, trustCheck(), SORTING, sorting(), CROSSWALK, crosswalk(), RETURN_LINKS, returnLinks(),
                FAQ_LINKS, faqLinks(), EDITOR_REVIEW, editorReview(), PUBLISHING, publishing(), WEEKLY_EMAIL, weeklyEmail(),
                READERS, readers());
    }

    private Step trustCheck() {
        JobRun last = trust.lastRun().map(r -> ran(r.ranAt(), ("Due rules read for %d duties. %d quotes checked, %d removed, %d waiting for RBI's text. "
                + "%d AI duties checked, %d pass every automatic check.")
                .formatted(r.dueRulesRead().values().stream().mapToInt(Integer::intValue).sum(), r.quotesVerified(), r.quotesRemoved(),
                        r.quotesWaitingForText(), r.checks() == null ? 0 : r.checks().checked(), r.checks() == null ? 0 : r.checks().autoChecked())))
                .orElse(null);
        return onTimer(TRUST_CHECK, "Check quotes and read due dates",
                "Reads a due rule for every duty that has none, and checks every unchecked quote against RBI's stored text of the "
                        + "paragraphs it cites. A quote the text doesn't contain is removed; one whose text isn't stored yet waits. "
                        + "Then runs the automatic checks on every AI duty again: exact sentence, figures, meaning words and due wording.",
                TrustBackfill.CRON, backfillsOn(), last,
                List.of("Duties without a due rule", "Unchecked quotes", "RBI's stored text of the cited paragraphs", "Live AI duties"),
                List.of("Due rules", "Quotes marked as RBI's words, or removed", "Each AI duty's automatic checks and label"));
    }

    private Step sorting() {
        JobRun last = classification.lastRun().map(r -> ran(r.ranAt(), "%d duties sorted by our rules. Penalised marks: %d set, %d cleared."
                .formatted(r.classified(), r.penalisedSet(), r.penalisedCleared()))).orElse(null);
        return onTimer(SORTING, "Sort duties by type",
                "Sorts every duty that has no type yet with our keyword rules, and marks the duties on a theme RBI has penalised.",
                ClassificationBackfill.CRON, backfillsOn(), last,
                List.of("Duties with no type yet", "Penalties and AI penalty notes"),
                List.of("Duty types and functions, shown as sorted by our keyword rules", "Penalised theme marks"));
    }

    private Step crosswalk() {
        CrosswalkBackfill.Report r = crosswalk.lastRun();
        JobRun last = r == null ? null : ran(r.ranAt(), "%d documents with RBI's text, %d with a repeal list, %d rows."
                .formatted(r.documentsWithText(), r.documentsWithList(), r.rows()));
        return onTimer(CROSSWALK, "Read repeal lists",
                "Reads the list of circulars each Master Direction repeals, so readers can see where an old circular went.",
                CrosswalkBackfill.CRON, true, last,
                List.of("RBI's stored text of every published document"),
                List.of("Rows of where old circulars went, pointing at the Direction that lists them"));
    }

    private Step returnLinks() {
        ReturnLinkBackfill.Report r = returnLinks.lastRun();
        JobRun last = r == null ? null : ran(r.ranAt(), "%d links from %d duties to %d of %d returns."
                .formatted(r.links(), r.obligationsLinked(), r.returnsLinked(), r.returns()));
        return onTimer(RETURN_LINKS, "Link duties to RBI returns",
                "Finds the RBI returns each duty names and rebuilds the links in one go, so they follow new AI runs and edits.",
                ReturnLinkBackfill.CRON, true, last,
                List.of("Every duty that is not retired", "RBI's list of returns"),
                List.of("Links from duties to returns, shown as our mapping"));
    }

    private Step faqLinks() {
        FaqLinkBackfill.Report r = faqLinks.lastRun();
        JobRun last = r == null ? null : ran(r.ranAt(), "%d questions against %d documents.".formatted(r.items(), r.documents()));
        // Not gated by any switch: it runs at every start-up and after every RBI import, so it runs by itself.
        return fixed(FAQ_LINKS, "Link RBI's FAQs to documents", Kind.TIMER, true,
                "Rebuilds the links from RBI's FAQ questions to our documents and paragraphs.",
                "At start-up, and after each run of Read RBI's pages.", last,
                List.of("RBI's FAQ questions and answers", "Published documents and their paragraph numbers"),
                List.of("FAQ links, marked as RBI's text or our mapping"));
    }

    private Step editorReview() {
        return fixed(EDITOR_REVIEW, "Editor review", Kind.PERSON,
                "An editor checks each duty against RBI's text beside it, fixes who it covers, and marks it reviewed. A review "
                        + "can be taken back. Readers' reports about a duty show beside it.",
                "Whenever an editor works through Admin, Review duties.", null,
                List.of("Duties not checked yet", "RBI's stored text of the paragraphs each one cites", "Readers' reports"),
                List.of("Reviewed duties, shown to readers as checked by an editor", "Who a duty covers, set by an editor",
                        "The register's change log and the admin log"));
    }

    private Step publishing() {
        return fixed(PUBLISHING, "Publish", Kind.PERSON,
                "A document is on the reader pages while it is marked published. Editors publish or unpublish it on its edit "
                        + "page; new notifications from RBI's pages are published as they are read.",
                "When an editor saves a document, and during Read RBI's pages.", null,
                List.of("Documents marked published"),
                List.of("The reader pages, the register, downloads and calendar files"));
    }

    private Step weeklyEmail() {
        // No start-up run: with the switch off or no usable cron it never runs on its own.
        String cron = HowItWorksService.liveCron(digestSettings.cron());
        boolean scheduled = digestSettings.enabled() && cron != null;
        boolean available = digestSettings.available();
        Instant next = available && scheduled ? Schedules.nextRun(cron, clock.instant()).orElse(null) : null;
        JobRun last = digest.lastRun().map(FixedSteps::digestRun).orElse(null);
        return new Step(WEEKLY_EMAIL, "Weekly email", Kind.TIMER,
                "Sends each confirmed reader the changes for their profile since their last email, and skips readers with "
                        + "nothing new. Nothing is sent while the trust gate is not met.",
                scheduled ? Schedules.describe(cron) + "." : "Turned off on this server.", cron, scheduled, available,
                available ? null : "Not set up: " + String.join(", ", digestSettings.missing()) + ".", next, last, null,
                List.of("Confirmed sign-ups and their profiles", "Changes to the register since each reader's last email", "The trust gate"),
                List.of("One email per reader with something new"));
    }

    private Step readers() {
        return fixed(READERS, "Readers' clicks and reports", Kind.READERS,
                "Counts what readers open, as daily totals per entity type they picked, and takes the errors they report on duties.",
                "Whenever a reader uses the site.", null,
                List.of("A reader's click: which document or tab, and the entity type they picked", "A reader's report on a duty"),
                List.of("Daily click totals for What people read", "Reports for the Reports page and Review duties"));
    }

    private static JobRun digestRun(DigestJob.RunReport r) {
        boolean sent = DigestJob.Outcome.SENT.name().equalsIgnoreCase(r.outcome());
        String summary = sent ? "Sent %d, nothing new for %d, %d failed.".formatted(r.sent(), r.nothingNew(), r.failed()) : r.reason();
        return new JobRun(null, null, r.ranAt(), r.ranAt(), sent ? Outcome.SUCCEEDED : Outcome.SKIPPED, summary, null);
    }

    /**
     * A morning backfill: its schedule, also run at start-up. Off when its switch is off on this server; at start-up
     * only when its cron is Spring's disabled "-" or can't be read.
     */
    private Step onTimer(String id, String name, String what, String cronPlaceholder, boolean on, JobRun last,
                         List<String> inputs, List<String> outputs) {
        String cron = HowItWorksService.liveCron(env.resolvePlaceholders(cronPlaceholder));
        boolean scheduled = on && cron != null;
        Instant next = scheduled ? Schedules.nextRun(cron, clock.instant()).orElse(null) : null;
        String when = !on ? "Turned off on this server." : cron == null ? "At start-up only." : Schedules.describe(cron) + ", and at start-up.";
        return new Step(id, name, Kind.TIMER, what, when, cron, scheduled, true, null, next, last, null, inputs, outputs);
    }

    /** A step with no timer of its own. */
    private static Step fixed(String id, String name, Kind kind, String what, String when, JobRun last, List<String> inputs,
                              List<String> outputs) {
        return fixed(id, name, kind, false, what, when, last, inputs, outputs);
    }

    /** {@code runsByItself}: true for a step with no cron that still runs on its own, such as at start-up. */
    private static Step fixed(String id, String name, Kind kind, boolean runsByItself, String what, String when, JobRun last,
                              List<String> inputs, List<String> outputs) {
        return new Step(id, name, kind, what, when, null, runsByItself, true, null, null, last, null, inputs, outputs);
    }

    private boolean backfillsOn() {
        return Boolean.parseBoolean(env.resolvePlaceholders(TrustBackfill.ENABLED));
    }

    /** A backfill's run as the page shows a job's: it records only when it ran and what it did. */
    private static JobRun ran(Instant at, String summary) {
        return new JobRun(null, null, at, at, Outcome.SUCCEEDED, summary, null);
    }
}
