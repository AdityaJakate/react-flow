package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.obligation.Obligation;
import com.eqomply.rbisimplify.obligation.ObligationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.*;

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

    /** A report as editors see it, with the duty's title. */
    public record ReportView(Long id, String obligationCode, String obligationTitle, String message, String contact,
                             java.time.Instant createdAt, String status) {}

    public record ReportPage(List<ReportView> items, int page, int size, long total) {}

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

    @Transactional(readOnly = true)
    public ReportPage list(String status, int page, int size) {
        String s = status(status);
        int n = Math.max(1, Math.min(size, MAX_PAGE));
        Page<ErrorReport> p = reports.findByStatusOrderByCreatedAtDescIdDesc(s, PageRequest.of(Math.max(0, page), n));
        Map<String, String> titles = titles(p.getContent().stream().map(r -> r.obligationCode).toList());
        return new ReportPage(p.getContent().stream().map(r -> view(r, titles)).toList(), p.getNumber(), p.getSize(), p.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<ReportView> forObligation(String code) {
        Obligation o = obligations.findByCode(code).orElseThrow(() -> new NotFoundException("Obligation " + code));
        Map<String, String> titles = Map.of(o.code, o.title);
        return reports.findByObligationCodeOrderByCreatedAtDescIdDesc(code).stream().map(r -> view(r, titles)).toList();
    }

    @Transactional
    public ReportView setStatus(long id, String status, String actor) {
        String s = status(status);
        ErrorReport r = reports.findById(id).orElseThrow(() -> new NotFoundException("Report " + id));
        r.status = s;
        audit.save(AuditLog.of(actor, "report_" + s, "error_report", String.valueOf(id), null));
        return view(r, titles(List.of(r.obligationCode)));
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

    private Map<String, String> titles(Collection<String> codes) {
        Map<String, String> out = new HashMap<>();
        obligations.findByCodeIn(new HashSet<>(codes)).forEach(o -> out.put(o.code, o.title));
        return out;
    }

    private static ReportView view(ErrorReport r, Map<String, String> titles) {
        return new ReportView(r.id, r.obligationCode, titles.get(r.obligationCode), r.message, r.contact, r.createdAt, r.status);
    }
}
