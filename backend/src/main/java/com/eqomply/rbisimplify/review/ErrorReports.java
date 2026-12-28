package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.digest.DigestTokens;
import com.eqomply.rbisimplify.obligation.ObligationRepository;
import com.eqomply.rbisimplify.obligation.ReviewState;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * "Looks wrong": readers send a typed report about a duty and follow it with a private link; editors read every one,
 * set its status with a note for the reader, and reply through a contact kept apart and shown masked.
 */
@Service
public class ErrorReports {
    static final int MIN_MESSAGE = 10;
    static final int MAX_MESSAGE = 2000;
    static final int MAX_CONTACT = 320;
    static final int MAX_CODE = 60;
    static final int MAX_PAGE = 200;
    static final int MAX_NOTE = 500;

    private final ErrorReportRepository reports;
    private final ReportContactRepository contacts;
    private final ObligationRepository obligations;
    private final AuditLogRepository audit;
    private final ObjectMapper json;
    private final Clock clock;

    public ErrorReports(ErrorReportRepository reports, ReportContactRepository contacts, ObligationRepository obligations,
                        AuditLogRepository audit, ObjectMapper json, Clock clock) {
        this.reports = reports; this.contacts = contacts; this.obligations = obligations; this.audit = audit; this.json = json;
        this.clock = clock;
    }

    /** The list filter that shows reports in every status. */
    public static final String ALL = ReportKinds.ALL;

    /**
     * A report as editors see it, with the duty's title and its document. reviewed: the duty's review state is
     * reviewed, so a link can open the Reviewed view. The contact is never sent: only whether there is one, masked, and
     * the day it will be deleted. A report always has its duty: deleting a duty deletes its reports (the foreign key
     * cascades), and a retired duty is still there. The duty's fields would be null and reviewed false only in the
     * defensive fallback below.
     */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record ReportView(Long id, String obligationCode, String obligationTitle, String documentCode, String documentTitle,
                             boolean reviewed, String message, String type, String typeLabel, String status, String statusLabel,
                             String statusNote, Instant createdAt, Instant statusChangedAt, Instant closedAt, boolean hasContact,
                             String contactMasked, LocalDate contactDeleteAfter) {}

    /** What a reader's tracking link shows: never the message or the contact. */
    public record PublicReport(String type, String typeLabel, String status, String statusLabel, String statusNote, Instant createdAt,
                               Instant statusChangedAt, Instant closedAt, String obligationCode, String obligationTitle,
                               String documentCode, String documentTitle) {}

    /** How many reports are in each state, whatever the list shows: new = open, done = closed, then each status. */
    public record StatusCounts(@JsonProperty("new") long fresh, long done, long received, long beingChecked, long fixed, long noChange) {}

    public record ReportPage(List<ReportView> items, int page, int size, long total, StatusCounts counts) {}

    /** Open and all reports for one duty. */
    public record Counts(int open, int total) {
        public static final Counts NONE = new Counts(0, 0);
    }

    /** The contact, revealed to an editor, and when it will be deleted. */
    public record Revealed(String contact, LocalDate deleteAfter) {}

    /** A report of type other. */
    @Transactional
    public String submit(String obligationCode, String message, String contact) {
        return submit(obligationCode, message, contact, null);
    }

    /**
     * Stores a report and returns its tracking token.
     *
     * @throws IllegalArgumentException with the words a reader sees (a 400)
     */
    @Transactional
    public String submit(String obligationCode, String message, String contact, String type) {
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
        r.obligationCode = code; r.message = m; r.createdAt = clock.instant(); r.type = ReportKinds.type(type);
        r.status = ReportKinds.RECEIVED; r.statusChangedAt = r.createdAt; r.token = DigestTokens.generate();
        reports.save(r);
        if (c != null) {
            ReportContact rc = new ReportContact();
            rc.reportId = r.id; rc.contact = c;
            contacts.save(rc);
        }
        return r.token;
    }

    /** The tracking page's view; 404 for a token that isn't one. */
    @Transactional(readOnly = true)
    public PublicReport track(String token) {
        if (!DigestTokens.wellFormed(token)) throw new NotFoundException("Report");
        ErrorReport r = reports.findByToken(token).filter(x -> DigestTokens.matches(x.token, token))
                .orElseThrow(() -> new NotFoundException("Report"));
        Duty d = duties(Set.of(r.obligationCode)).getOrDefault(r.obligationCode, Duty.GONE);
        return new PublicReport(r.type, ReportKinds.TYPES.get(r.type), r.status, ReportKinds.STATUSES.get(r.status), r.statusNote,
                r.createdAt, r.statusChangedAt, r.closedAt, r.obligationCode, d.title(), d.documentCode(), d.documentTitle());
    }

    /**
     * One page of reports, newest first. {@code status}: new (open), done (closed), all, or one status; {@code type}:
     * only reports of this type, or null for all. counts covers every report.
     */
    @Transactional(readOnly = true)
    public ReportPage list(String status, String type, int page, int size) {
        List<String> statuses = ReportKinds.filter(status);
        PageRequest request = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, MAX_PAGE)));
        Page<ErrorReport> p = type == null ? reports.findByStatusInOrderByCreatedAtDescIdDesc(statuses, request)
                : reports.findByStatusInAndTypeOrderByCreatedAtDescIdDesc(statuses, ReportKinds.type(type), request);
        return new ReportPage(views(p.getContent()), p.getNumber(), p.getSize(), p.getTotalElements(), statusCounts());
    }

    @Transactional(readOnly = true)
    public ReportPage list(String status, int page, int size) {
        return list(status, null, page, size);
    }

    @Transactional(readOnly = true)
    public List<ReportView> forObligation(String code) {
        if (obligations.findByCode(code).isEmpty()) throw new NotFoundException("Obligation " + code);
        return views(reports.findByObligationCodeOrderByCreatedAtDescIdDesc(code));
    }

    @Transactional
    public ReportView setStatus(long id, String status, String actor) {
        return setStatus(id, status, null, actor);
    }

    /**
     * Sets the status and the note the reader sees. Closing it (fixed, no change) sets its contact to be deleted 90
     * days from today; opening it again keeps the contact.
     */
    @Transactional
    public ReportView setStatus(long id, String status, String note, String actor) {
        String s = ReportKinds.status(status);
        String n = note == null || note.isBlank() ? null : note.strip();
        if (n != null && n.length() > MAX_NOTE) throw new IllegalArgumentException("Keep the note under 500 characters.");
        ErrorReport r = reports.findById(id).orElseThrow(() -> new NotFoundException("Report " + id));
        Instant now = clock.instant();
        if (!s.equals(r.status)) r.statusChangedAt = now;
        r.status = s;
        if (note != null) r.statusNote = n;
        r.closedAt = ReportKinds.closed(s) ? (r.closedAt != null ? r.closedAt : now) : null;
        contacts.findById(r.id).ifPresent(c -> c.deleteAfter = r.closedAt == null ? null
                : LocalDate.ofInstant(r.closedAt, clock.getZone()).plusDays(ContactMask.KEEP_DAYS));
        audit.save(AuditLog.of(actor, "report_" + s, "error_report", String.valueOf(id),
                n == null ? null : json.createObjectNode().put("note", n)));
        return views(List.of(r)).get(0);
    }

    /** The contact for an editor to reply; the reveal is written to the admin log. 404 when there is none. */
    @Transactional
    public Revealed revealContact(long id, String actor) {
        ErrorReport r = reports.findById(id).orElseThrow(() -> new NotFoundException("Report " + id));
        ReportContact c = contacts.findById(r.id).orElseThrow(() -> new NotFoundException("A contact for report " + id));
        audit.save(AuditLog.of(actor, "reveal_contact", "error_report", String.valueOf(id),
                json.createObjectNode().put("obligation", r.obligationCode)));
        return new Revealed(c.contact, c.deleteAfter);
    }

    /** Deletes contacts 90 days after their report closed; returns how many. */
    @Transactional
    public int deleteDueContacts() {
        return contacts.deleteDue(LocalDate.now(clock));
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

    private StatusCounts statusCounts() {
        Map<String, Long> byStatus = new HashMap<>();
        for (Object[] row : reports.countByStatus()) byStatus.put((String) row[0], ((Number) row[1]).longValue());
        long received = byStatus.getOrDefault(ReportKinds.RECEIVED, 0L), checking = byStatus.getOrDefault(ReportKinds.BEING_CHECKED, 0L);
        long fixed = byStatus.getOrDefault(ReportKinds.FIXED, 0L), none = byStatus.getOrDefault(ReportKinds.NO_CHANGE, 0L);
        return new StatusCounts(received + checking, fixed + none, received, checking, fixed, none);
    }

    /** The duty a report is about, as the list shows it. */
    private record Duty(String title, String documentCode, String documentTitle, boolean reviewed) {
        /**
         * A defensive fallback only: error_report.obligation_code cascades on delete, so a report whose duty is gone
         * can't be listed. Kept so a race between the two queries shows nulls instead of failing the page.
         */
        static final Duty GONE = new Duty(null, null, null, false);
    }

    /** The reports with their duties and contacts, looked up in one query each for all of them. */
    private List<ReportView> views(List<ErrorReport> rs) {
        Map<String, Duty> duties = duties(rs.stream().map(r -> r.obligationCode).collect(Collectors.toSet()));
        Map<Long, ReportContact> cs = rs.isEmpty() ? Map.of() : contacts.findByReportIdIn(rs.stream().map(r -> r.id).toList()).stream()
                .collect(Collectors.toMap(c -> c.reportId, c -> c));
        return rs.stream().map(r -> view(r, duties.getOrDefault(r.obligationCode, Duty.GONE), cs.get(r.id))).toList();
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

    private static ReportView view(ErrorReport r, Duty duty, ReportContact c) {
        return new ReportView(r.id, r.obligationCode, duty.title(), duty.documentCode(), duty.documentTitle(), duty.reviewed(),
                r.message, r.type, ReportKinds.TYPES.get(r.type), r.status, ReportKinds.STATUSES.get(r.status), r.statusNote,
                r.createdAt, r.statusChangedAt, r.closedAt, c != null, c == null ? null : ContactMask.mask(c.contact),
                c == null ? null : c.deleteAfter);
    }
}
