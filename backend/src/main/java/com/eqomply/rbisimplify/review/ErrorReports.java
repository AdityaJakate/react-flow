package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.obligation.ObligationRepository;
import com.eqomply.rbisimplify.obligation.ReviewState;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.*;
import java.util.stream.Collectors;

/** "Report an error": readers send a message about a duty; editors read every one and mark it done. */
@Service
public class ErrorReports {
    static final int MIN_MESSAGE = 10;
    static final int MAX_MESSAGE = 2000;
    static final int MAX_CONTACT = 320;
    static final int MAX_CODE = 60;
    static final int MAX_PAGE = 200;

    private final ErrorReportRepository reports;
    private final ObligationRepository obligations;
    private final AuditLogRepository audit;
    private final Clock clock;

    public ErrorReports(ErrorReportRepository reports, ObligationRepository obligations, AuditLogRepository audit, Clock clock) {
        this.reports = reports; this.obligations = obligations; this.audit = audit; this.clock = clock;
    }

    /** The list filter that shows reports in either state. */
    public static final String ALL = "all";

    /**
     * A report as editors see it, with the duty's title and its document. reviewed: the duty's review state is
     * reviewed, so a link can open the Reviewed view. A report always has its duty: deleting a duty deletes its
     * reports (the foreign key cascades), and a retired duty is still there. The duty's fields would be null and
     * reviewed false only in the defensive fallback below.
     */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record ReportView(Long id, String obligationCode, String obligationTitle, String documentCode, String documentTitle,
                             boolean reviewed, String message, String contact, java.time.Instant createdAt, String status) {}

    /** How many reports are in each state, whatever the list shows. */
    public record StatusCounts(@JsonProperty("new") long fresh, long done) {}

    public record ReportPage(List<ReportView> items, int page, int size, long total, StatusCounts counts) {}

    /** New and all reports for one duty. */
    public record Counts(int open, int total) {
        public static final Counts NONE = new Counts(0, 0);
    }

    /** @throws IllegalArgumentException with the words a reader sees (a 400) */
    @Transactional
    public void submit(String obligationCode, String message, String contact) {
        String m = message == null ? "" : message.strip();
        int length = m.codePointCount(0, m.length());
        if (length < MIN_MESSAGE) throw new IllegalArgumentException("Tell us a little more: at least 10 characters.");
        if (length > MAX_MESSAGE) throw new IllegalArgumentException("Keep it under 2000 characters.");
        String c = contact == null || contact.isBlank() ? null : contact.strip();
        if (c != null && c.length() > MAX_CONTACT) throw new IllegalArgumentException("Contact can be at most 320 characters.");
        String code = obligationCode == null ? "" : obligationCode.strip();
        if (code.isEmpty() || code.length() > MAX_CODE) throw new IllegalArgumentException("Choose the duty this report is about.");
        if (obligations.findByCode(code).isEmpty()) throw new IllegalArgumentException("No duty has the code " + code + ".");
        ErrorReport r = new ErrorReport();
        r.obligationCode = code; r.message = m; r.contact = c; r.createdAt = clock.instant();
        reports.save(r);
    }

    /** One page of reports, newest first. {@code status}: new, done or all. counts covers every report. */
    @Transactional(readOnly = true)
    public ReportPage list(String status, int page, int size) {
        PageRequest request = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, MAX_PAGE)));
        Page<ErrorReport> p = ALL.equals(status) ? reports.findAllByOrderByCreatedAtDescIdDesc(request)
                : reports.findByStatusOrderByCreatedAtDescIdDesc(status(status), request);
        return new ReportPage(views(p.getContent()), p.getNumber(), p.getSize(), p.getTotalElements(), statusCounts());
    }

    @Transactional(readOnly = true)
    public List<ReportView> forObligation(String code) {
        if (obligations.findByCode(code).isEmpty()) throw new NotFoundException("Obligation " + code);
        return views(reports.findByObligationCodeOrderByCreatedAtDescIdDesc(code));
    }

    @Transactional
    public ReportView setStatus(long id, String status, String actor) {
        String s = status(status);
        ErrorReport r = reports.findById(id).orElseThrow(() -> new NotFoundException("Report " + id));
        r.status = s;
        audit.save(AuditLog.of(actor, "report_" + s, "error_report", String.valueOf(id), null));
        return views(List.of(r)).get(0);
    }

    /** Open and total reports per obligation code; codes without reports are left out. */
    @Transactional(readOnly = true)
    public Map<String, Counts> counts(Collection<String> codes) {
        if (codes.isEmpty()) return Map.of();
        Map<String, Counts> out = new HashMap<>();
        for (Object[] row : reports.countsFor(codes))
            out.put((String) row[0], new Counts(((Number) row[1]).intValue(), ((Number) row[2]).intValue()));
        return out;
    }

    private static String status(String status) {
        if (ErrorReport.NEW.equals(status) || ErrorReport.DONE.equals(status)) return status;
        throw new IllegalArgumentException("status must be new or done.");
    }

    private StatusCounts statusCounts() {
        Map<String, Long> byStatus = new HashMap<>();
        for (Object[] row : reports.countByStatus()) byStatus.put((String) row[0], ((Number) row[1]).longValue());
        return new StatusCounts(byStatus.getOrDefault(ErrorReport.NEW, 0L), byStatus.getOrDefault(ErrorReport.DONE, 0L));
    }

    /** The duty a report is about, as the list shows it. */
    private record Duty(String title, String documentCode, String documentTitle, boolean reviewed) {
        /**
         * A defensive fallback only: error_report.obligation_code cascades on delete, so a report whose duty is gone
         * can't be listed. Kept so a race between the two queries shows nulls instead of failing the page.
         */
        static final Duty GONE = new Duty(null, null, null, false);
    }

    /** The reports with their duties, looked up in one query for all of them. */
    private List<ReportView> views(List<ErrorReport> rs) {
        Map<String, Duty> duties = duties(rs.stream().map(r -> r.obligationCode).collect(Collectors.toSet()));
        return rs.stream().map(r -> view(r, duties.getOrDefault(r.obligationCode, Duty.GONE))).toList();
    }

    private Map<String, Duty> duties(Set<String> codes) {
        if (codes.isEmpty()) return Map.of();
        Map<String, Duty> out = new HashMap<>();
        for (Object[] row : obligations.reportHeadings(codes)) {
            String shortTitle = (String) row[3];
            out.put((String) row[0], new Duty((String) row[1], (String) row[2], shortTitle != null ? shortTitle : (String) row[4],
                    row[5] == ReviewState.REVIEWED));
        }
        return out;
    }

    private static ReportView view(ErrorReport r, Duty duty) {
        return new ReportView(r.id, r.obligationCode, duty.title(), duty.documentCode(), duty.documentTitle(), duty.reviewed(),
                r.message, r.contact, r.createdAt, r.status);
    }
}
