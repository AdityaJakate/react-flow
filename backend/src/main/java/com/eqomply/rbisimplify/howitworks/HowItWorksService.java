package com.eqomply.rbisimplify.howitworks;

import com.eqomply.rbisimplify.howitworks.HowItWorks.Kind;
import com.eqomply.rbisimplify.howitworks.HowItWorks.Parser;
import com.eqomply.rbisimplify.howitworks.HowItWorks.Step;
import com.eqomply.rbisimplify.jobs.AiCheckJob;
import com.eqomply.rbisimplify.jobs.BackfillDutyDatesJob;
import com.eqomply.rbisimplify.jobs.ScanDutySentencesJob;
import com.eqomply.rbisimplify.jobs.AiDutyPassJob;
import com.eqomply.rbisimplify.jobs.DeleteReportContactsJob;
import com.eqomply.rbisimplify.jobs.AiSimplifyJob;
import com.eqomply.rbisimplify.jobs.GoldenScoreJob;
import com.eqomply.rbisimplify.jobs.JobRun;
import com.eqomply.rbisimplify.jobs.JobRunner;
import com.eqomply.rbisimplify.jobs.JobView;
import com.eqomply.rbisimplify.jobs.RbiImportJob;
import com.eqomply.rbisimplify.jobs.ReanchorQuotesJob;
import com.eqomply.rbisimplify.jobs.RssIngestJob;
import com.eqomply.rbisimplify.jobs.ScheduledJob;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The admin's How it works page: how a document goes from RBI's site to readers, step by step with live schedules and
 * last runs, then the rules each parser follows and what it can't do, then what the app as a whole can't do.
 */
@Service
public class HowItWorksService {
    /** Pipeline order. A scheduled job not named here goes just before the editor's review. */
    static final List<String> ORDER = List.of(RssIngestJob.ID, RbiImportJob.ID, com.eqomply.rbisimplify.jobs.RereadRbiTextJob.ID,
            com.eqomply.rbisimplify.jobs.ApplyAmendmentsJob.ID, AiSimplifyJob.ID, FixedSteps.TRUST_CHECK, ReanchorQuotesJob.ID,
            BackfillDutyDatesJob.ID, ScanDutySentencesJob.ID, com.eqomply.rbisimplify.jobs.ReadDefinedTermsJob.ID,
            FixedSteps.SORTING, FixedSteps.CROSSWALK, FixedSteps.RETURN_LINKS, FixedSteps.FAQ_LINKS, AiDutyPassJob.ID,
            AiCheckJob.ID, GoldenScoreJob.ID, FixedSteps.EDITOR_REVIEW, FixedSteps.PUBLISHING, FixedSteps.WEEKLY_EMAIL, FixedSteps.READERS,
            DeleteReportContactsJob.ID);

    private final JobRunner runner;
    private final Map<String, ScheduledJob> jobs;
    private final FixedSteps fixed;
    private final List<HowItWorksPart> parts;

    /** {@code parts} come in their beans' @Order, which follows the flow. */
    public HowItWorksService(JobRunner runner, List<ScheduledJob> jobs, FixedSteps fixed, List<HowItWorksPart> parts) {
        this.runner = runner; this.fixed = fixed; this.parts = List.copyOf(parts);
        this.jobs = jobs.stream().collect(Collectors.toMap(ScheduledJob::id, Function.identity()));
    }

    public HowItWorks describe() {
        return new HowItWorks(steps(), parts.stream().map(Parser::of).toList(), KnownLimits.ALL);
    }

    List<Step> steps() {
        Map<String, Step> byId = new LinkedHashMap<>(fixed.all());
        List<String> others = new ArrayList<>();
        for (JobView v : runner.views()) {
            byId.put(v.id(), jobStep(v, jobs.get(v.id())));
            if (!ORDER.contains(v.id())) others.add(v.id());
        }
        List<String> order = new ArrayList<>(ORDER);
        order.addAll(order.indexOf(FixedSteps.EDITOR_REVIEW), others);
        return order.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** A scheduled job as a step, with its live schedule, next run and last finished run. */
    static Step jobStep(JobView v, ScheduledJob job) {
        String cron = liveCron(v.cron());
        JobRun last = v.runs().isEmpty() ? null : v.runs().get(0);
        List<String> inputs = job == null ? List.of() : job.inputs();
        List<String> outputs = job == null ? List.of() : job.outputs();
        return new Step(v.id(), v.name(), Kind.JOB, v.description(), when(v, cron), cron, v.scheduled() && cron != null, v.available(),
                v.unavailableReason(), cron == null ? null : v.nextRunAt(), last, v.id(), inputs, outputs);
    }

    /**
     * The cron a timer really fires on, or null when it has none: missing, Spring's disabled cron ("-",
     * {@link Scheduled#CRON_DISABLED}) or an expression Spring can't read. Shared by jobs and the fixed steps' timers.
     */
    static String liveCron(String cron) {
        if (cron == null || cron.isBlank()) return null;
        String c = cron.trim();
        return Scheduled.CRON_DISABLED.equals(c) || !CronExpression.isValidExpression(c) ? null : c;
    }

    static String when(JobView v, String cron) {
        if (cron == null) return "Only when an editor presses Run now on the Jobs page.";
        if (!v.scheduled()) return "Its schedule is off on this server, so only when an editor presses Run now (otherwise "
                + lowerFirst(v.scheduleText()) + ").";
        return v.scheduleText() + ".";
    }

    /** "every day at 01:30 IST" for "Every day at 01:30 IST", to go inside a sentence. */
    private static String lowerFirst(String s) {
        return s.isEmpty() ? s : s.substring(0, 1).toLowerCase(Locale.ROOT) + s.substring(1);
    }
}
