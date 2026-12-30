package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.review.ErrorReports;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Deletes readers' contacts 90 days after their report was closed (DPDP Act 2023). Runs every day, and by hand from
 * the Jobs page.
 */
@Component
@Order(20)
public class DeleteReportContactsJob implements ScheduledJob {
    public static final String ID = "delete-report-contacts";
    public static final String CRON = "${app.reports.contact-cron:0 15 4 * * *}";

    private final ErrorReports reports;
    private final String cron;

    public DeleteReportContactsJob(ErrorReports reports, @Value(CRON) String cron) {
        this.reports = reports; this.cron = cron;
    }

    @Override public String id() { return ID; }
    @Override public String name() { return "Delete readers' contacts"; }
    @Override public String description() {
        return "Deletes the email or phone number a reader left with a report, 90 days after the report was marked fixed or "
                + "checked with no change.";
    }
    @Override public List<String> inputs() { return List.of("Readers' contacts whose report was closed 90 days ago or more"); }
    @Override public List<String> outputs() { return List.of("Those contacts, deleted"); }
    @Override public String cron() { return cron; }
    @Override public boolean scheduled() { return true; }

    @Override public JobResult run() {
        int n = reports.deleteDueContacts();
        return JobResult.succeeded(n == 0 ? "No contacts were due for deletion." : n + (n == 1 ? " contact" : " contacts") + " deleted.",
                Map.of("deleted", n));
    }
}
