package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.obligation.DutyFactsBackfill;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

import static com.eqomply.rbisimplify.jobs.ServiceResults.*;

/**
 * Sets every duty's three dates (issued, in force from, first due) and reads who must do each AI duty that has no
 * bearer yet ({@link DutyFactsBackfill}). No schedule and no AI; new readings and edits set both as they store.
 */
@Component
@Order(9)
public class BackfillDutyDatesJob implements ScheduledJob {
    public static final String ID = "backfill-duty-dates";

    private final DutyFactsBackfill service;

    public BackfillDutyDatesJob(DutyFactsBackfill service) { this.service = service; }

    @Override public String id() { return ID; }
    @Override public String name() { return "Set duty dates and who must do them"; }
    @Override public String description() {
        return "Works out each duty's issue date, the day it is in force from and its first due date, and reads from RBI's "
                + "sentence who must do each AI duty. Duties that aren't the entity's leave the register but are kept.";
    }
    @Override public java.util.List<String> inputs() {
        return java.util.List.of("Every stored duty and its due rule", "Each document's dates and commencement sentence", "Each AI duty's exact sentence");
    }
    @Override public java.util.List<String> outputs() {
        return java.util.List.of("Three dates per duty", "Who must do each AI duty, where no editor set it");
    }
    @Override public String cron() { return Scheduled.CRON_DISABLED; }
    @Override public boolean scheduled() { return false; }

    @Override public JobResult run() {
        DutyFactsBackfill.Report r = service.run();
        if (r == null) return JobResult.skipped(null, Map.of("skipped", "a run is already going"));
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("ranAt", r.ranAt().toString());
        raw.put("documents", r.documents());
        raw.put("duties", r.duties());
        raw.put("datesChanged", r.datesChanged());
        raw.put("inForceAhead", r.inForceAhead());
        raw.put("withFirstDue", r.withFirstDue());
        raw.put("bearersRead", r.bearersRead());
        raw.put("bearersChanged", r.bearersChanged());
        raw.put("notEntity", r.notEntity());
        raw.put("bearersKeptChecked", r.bearersKeptChecked());
        String summary = quantity(r.duties(), "duty", "duties") + ": dates changed on " + grouped(r.datesChanged()) + ", "
                + grouped(r.inForceAhead()) + " in force from a later day, " + grouped(r.withFirstDue()) + " with a first due date. "
                + "Bearer read for " + grouped(r.bearersRead()) + " AI duties; " + quantity(r.notEntity(), "live duty is", "live duties are")
                + " not the entity's."
                + (r.bearersKeptChecked() == 0 ? "" : " " + quantity(r.bearersKeptChecked(), "checked duty reads", "checked duties read")
                        + " as someone else's but stays in the register for an editor to decide.");
        return JobResult.succeeded(summary, raw);
    }
}
