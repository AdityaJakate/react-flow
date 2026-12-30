package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.common.ConflictException;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.obligation.*;
import com.eqomply.rbisimplify.obligation.ObligationText.FieldChange;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An editor's verdicts on duties: accept, edit, reject, split, merge, add a missed duty, take back, and the second
 * check by another editor. Each verdict adds a row to the duty's review record ({@link ReviewRecorder}) and nothing is
 * ever erased. Edited fields are locked against the AI; rejected, split and merged AI duties are remembered
 * ({@link ObligationRejections}); verdicts that change meaning or touch high-risk duties wait for a second editor
 * ({@link SecondCheckPolicy}); lines checked by one editor are sampled for the blind audit ({@link ReviewAudits}).
 */
@Service
public class ReviewVerdicts {
    static final int MAX_NOTE = 1000;
    static final int MAX_SPLIT = 10;
    static final int MAX_MERGE = 10;
    private static final Pattern CODE_NUMBER = Pattern.compile("-(\\d+)$");

    private final ObligationRepository obligations;
    private final DocumentRepository documents;
    private final ReviewRecorder recorder;
    private final ObligationReviewRepository reviews;
    private final ObligationRejections rejections;
    private final ReviewAudits audits;
    private final ObligationChangeLog changeLog;
    private final AuditLogRepository auditLog;
    private final ReviewQueue queue;
    private final ObjectMapper json;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public ReviewVerdicts(ObligationRepository obligations, DocumentRepository documents, ReviewRecorder recorder,
                          ObligationReviewRepository reviews, ObligationRejections rejections, ReviewAudits audits,
                          ObligationChangeLog changeLog, AuditLogRepository auditLog, ReviewQueue queue, ObjectMapper json, Clock clock,
                          ApplicationEventPublisher events) {
        this.obligations = obligations; this.documents = documents; this.recorder = recorder; this.reviews = reviews;
        this.rejections = rejections; this.audits = audits; this.changeLog = changeLog; this.auditLog = auditLog; this.queue = queue;
        this.json = json; this.clock = clock; this.events = events;
    }

    /** One duty to add, by itself or as part of a split. {@code para} defaults to the split duty's citation. */
    public record NewDuty(String title, String plain, String dueText, String para, String quote, String dutyType, List<String> functions,
                          String reasonCode, String note) {}

    /** POST /api/admin/obligations/{code}/verdict. */
    public record Request(String verdict, String reasonCode, String note, String aiLineSha, DutyEdit.Changes changes,
                          List<NewDuty> splitInto, List<String> mergeWith) {}

    /**
     * What a verdict did. {@code created}: new codes (split, add); {@code retired}: codes retired now; {@code secondCheck}:
     * "pending" when it waits for a second editor; {@code item}: the duty as the review screen shows it now.
     */
    public record Result(String code, String verdict, long reviewId, List<String> created, List<String> retired, String secondCheck,
                         String message, ReviewQueue.ReviewItem item) {}

    /** What one verdict changed, before the result is built. */
    private record Outcome(long reviewId, List<String> created, List<String> retired, String message) {}

    /**
     * @throws IllegalArgumentException for a bad request (a 400)
     * @throws NotFoundException for an unknown duty
     * @throws ConflictException when the verdict can't be made now: the duty changed since it was shown, it waits for a
     *                           second check, the second check would be by the same editor, and the like
     */
    @Transactional
    public Result decide(String code, Request req, String actor) {
        if (req == null || req.verdict() == null) throw new IllegalArgumentException("Say which verdict: accept, edit, reject, split, merge, take_back, second_check_pass or second_check_fail.");
        Verdict v = Verdict.of(req.verdict());
        if (v == Verdict.ADD) throw new IllegalArgumentException("Add a missed duty with POST /api/admin/documents/{code}/duties.");
        if (v == Verdict.REOPEN) throw new IllegalArgumentException("reopen is written when RBI's text changes; take the duty back instead.");
        if (v == Verdict.CARVE_OUT_CONFIRM || v == Verdict.CARVE_OUT_REJECT)
            throw new IllegalArgumentException("Confirm or turn down a carve-out with POST /api/admin/obligations/{code}/carve-out.");
        String reason = reason(req.reasonCode(), req.note(), v.needsReason);
        String note = note(req.note());
        Obligation o = obligations.lockByCode(code).orElseThrow(() -> new NotFoundException("Obligation " + code));
        if (req.aiLineSha() != null && !req.aiLineSha().isBlank() && !req.aiLineSha().equals(ReviewFingerprints.aiLineSha(o)))
            throw new ConflictException("This duty changed since you opened it. Open it again before deciding.");
        allowed(o, v, actor);
        ParagraphIndex index = ParagraphIndex.of(o.document);
        Outcome out = switch (v) {
            case ACCEPT -> accept(o, index, reason, note, actor);
            case EDIT -> edit(o, index, req.changes(), reason, note, actor);
            case REJECT -> reject(o, index, reason, note, actor);
            case SPLIT -> split(o, index, req.splitInto(), reason, note, actor);
            case MERGE -> merge(o, index, req.mergeWith(), req.changes(), reason, note, actor);
            case TAKE_BACK -> takeBack(o, index, reason, note, actor);
            case SECOND_CHECK_PASS -> secondCheck(o, index, true, reason, note, actor);
            case SECOND_CHECK_FAIL -> secondCheck(o, index, false, reason, note, actor);
            case ADD, REOPEN, CARVE_OUT_CONFIRM, CARVE_OUT_REJECT -> throw new IllegalStateException();
        };
        log(actor, v, o, reason);
        obligations.flush();
        if (v != Verdict.ACCEPT) events.publishEvent(new DutiesChanged(o.document.id));
        return new Result(o.code, v.value, out.reviewId(), out.created(), out.retired(), o.secondCheck, out.message(), queue.item(o.code));
    }

    /** POST /api/admin/documents/{code}/duties: an editor adds a duty the AI missed. */
    @Transactional
    public Result add(String documentCode, NewDuty duty, String actor) {
        Document d = documents.findByCode(documentCode).orElseThrow(() -> new NotFoundException("Document " + documentCode));
        if (duty == null) throw new IllegalArgumentException("Send the duty: at least its title and the paragraph it comes from.");
        String reason = reason(duty.reasonCode(), duty.note(), false);
        ParagraphIndex index = ParagraphIndex.of(d);
        if (duty.para() == null || duty.para().isBlank()) throw new IllegalArgumentException("Say which paragraph sets this duty.");
        Created c = create(d, index, duty, null, actor, reason, note(duty.note()), 1000 + obligations.findByDocumentOrderBySortOrder(d).size());
        log(actor, Verdict.ADD, c.o(), reason);
        obligations.flush();
        events.publishEvent(new DutiesChanged(d.id));
        String message = c.o().secondCheckPending() ? "Added. It waits for a second check by another editor because it is high risk."
                : "Added and marked checked.";
        return new Result(c.o().code, Verdict.ADD.value, c.row().id, List.of(c.o().code), List.of(), c.o().secondCheck, message, queue.item(c.o().code));
    }

    // ---------- rules on what may be decided now ----------

    private static void allowed(Obligation o, Verdict v, String actor) {
        if (o.retired()) {
            if (v == Verdict.TAKE_BACK && Obligation.RETIRED_REJECTED.equals(o.retiredReason)) return;
            if (Obligation.RETIRED_AMENDED.equals(o.retiredReason))
                throw new ConflictException("An amendment deleted this duty's paragraph, so it takes no verdict. Say where it went on the Successors page.");
            if (v == Verdict.TAKE_BACK && o.retiredReason != null)
                throw new ConflictException("A " + (Obligation.RETIRED_SPLIT.equals(o.retiredReason) ? "split" : "merge")
                        + " can't be taken back in one step: reject or edit the duties that replaced it, and add the duty again if needed.");
            throw new ConflictException("This duty is retired" + (o.retiredReason == null ? "" : " (" + o.retiredReason + ")")
                    + ", so it takes no verdict" + (Obligation.RETIRED_REJECTED.equals(o.retiredReason) ? " but take back." : "."));
        }
        boolean secondCheck = v == Verdict.SECOND_CHECK_PASS || v == Verdict.SECOND_CHECK_FAIL;
        if (o.secondCheckPending() && !secondCheck && v != Verdict.TAKE_BACK)
            throw new ConflictException("This duty waits for a second check by another editor. Pass or fail that first, or take it back.");
        if (secondCheck) {
            if (!o.secondCheckPending()) throw new ConflictException("No second check waits for this duty.");
            if (actor.equals(o.secondCheckFrom))
                throw new ConflictException("A second check needs a different editor than the one who made the verdict.");
        }
    }

    /** The reason code, checked; required when {@code required}. A note is required for "other". */
    static String reason(String reasonCode, String note, boolean required) {
        if (reasonCode == null || reasonCode.isBlank()) {
            if (required) throw new IllegalArgumentException("Give a reason (reasonCode) for this verdict.");
            return null;
        }
        ReasonCode r = ReasonCode.of(reasonCode.strip());
        if (r.needsNote() && (note == null || note.isBlank())) throw new IllegalArgumentException("Say what the reason is in the note.");
        return r.code;
    }

    static String note(String note) {
        if (note == null || note.isBlank()) return null;
        String n = note.strip();
        if (n.length() > MAX_NOTE) throw new IllegalArgumentException("Keep the note under 1000 characters.");
        return n;
    }

    // ---------- the verdicts ----------

    private Outcome accept(Obligation o, ParagraphIndex index, String reason, String note, String actor) {
        Instant now = clock.instant();
        o.markReviewed(true, actor, now);
        o.reopenedReason = null;
        audits.cancelOpen(o.code);
        boolean risky = DutyRisk.highRisk(o);
        String wait = SecondCheckPolicy.waitFor(Verdict.ACCEPT, risky, audits.modeFor(o.dutyType), false);
        ObligationReview row = recorder.record(o, index, Verdict.ACCEPT, reason, note, actor, Map.of(), List.of(), null);
        changeLog.reviewed(o, actor, true);
        if (wait != null) {
            o.awaitSecondCheck(wait, actor, now);
            return new Outcome(row.id, List.of(), List.of(), "Checked once. It waits for a second check by another editor because "
                    + SecondCheckPolicy.waitWords(wait, List.of()) + ".");
        }
        audits.maybeSample(o, row, risky);
        return new Outcome(row.id, List.of(), List.of(), "Marked checked.");
    }

    private Outcome edit(Obligation o, ParagraphIndex index, DutyEdit.Changes changes, String reason, String note, String actor) {
        if (changes == null || changes.empty()) throw new IllegalArgumentException("Send the changes: at least one field to change.");
        boolean riskyBefore = DutyRisk.highRisk(o);
        Map<String, FieldChange> diff = applyChanges(o, index, changes, actor);
        if (diff.isEmpty()) throw new IllegalArgumentException("Nothing to change: every field already says that.");
        Instant now = clock.instant();
        o.markReviewed(true, actor, now);
        o.reopenedReason = null;
        audits.cancelOpen(o.code);
        boolean risky = riskyBefore || DutyRisk.highRisk(o);
        List<DutyEdit.MeaningChange> meaning = DutyEdit.meaningChanges(diff);
        String wait = SecondCheckPolicy.waitFor(Verdict.EDIT, risky, audits.modeFor(o.dutyType), !meaning.isEmpty());
        ObligationReview row = recorder.record(o, index, Verdict.EDIT, reason, note, actor, diff, List.of(), null);
        if (wait != null) {
            o.awaitSecondCheck(wait, actor, now);
            return new Outcome(row.id, List.of(), List.of(), "Saved and locked. It waits for a second check by another editor because "
                    + SecondCheckPolicy.waitWords(wait, meaning) + ".");
        }
        audits.maybeSample(o, row, risky);
        return new Outcome(row.id, List.of(), List.of(), "Saved, locked and marked checked.");
    }

    private Outcome reject(Obligation o, ParagraphIndex index, String reason, String note, String actor) {
        Instant now = clock.instant();
        audits.cancelOpen(o.code);
        ObligationReview row = recorder.record(o, index, Verdict.REJECT, reason, note, actor, Map.of(), List.of(), null);
        if (DutyRisk.highRisk(o)) {
            o.awaitSecondCheck("reject", actor, now);
            return new Outcome(row.id, List.of(), List.of(), "It waits for a second check by another editor because "
                    + SecondCheckPolicy.waitWords("reject", List.of()) + ".");
        }
        retireByEditor(o, Obligation.RETIRED_REJECTED, List.of(), "reject", actor);
        return new Outcome(row.id, List.of(), List.of(o.code), "Rejected: retired, and the AI won't add it back.");
    }

    private Outcome split(Obligation o, ParagraphIndex index, List<NewDuty> parts, String reason, String note, String actor) {
        if (parts == null || parts.size() < 2 || parts.size() > MAX_SPLIT)
            throw new IllegalArgumentException("Split into 2 to 10 duties (splitInto).");
        audits.cancelOpen(o.code);
        List<String> created = new ArrayList<>();
        for (NewDuty p : parts) {
            Created c = create(o.document, index, p, o, actor, reason, "Split from " + o.code + ".", o.sortOrder);
            created.add(c.o().code);
        }
        ObligationReview row = recorder.record(o, index, Verdict.SPLIT, reason, note, actor, Map.of(), created, null);
        retireByEditor(o, Obligation.RETIRED_SPLIT, created, "split", actor);
        return new Outcome(row.id, created, List.of(o.code), "Split into " + created.size() + " duties; the original is retired.");
    }

    private Outcome merge(Obligation o, ParagraphIndex index, List<String> others, DutyEdit.Changes changes, String reason, String note,
                          String actor) {
        if (others == null || others.isEmpty() || others.size() > MAX_MERGE)
            throw new IllegalArgumentException("Name 1 to 10 other duties of the same document to merge into this one (mergeWith).");
        List<Obligation> merged = new ArrayList<>();
        for (String c : new LinkedHashSet<>(others)) {
            if (c.equals(o.code)) throw new IllegalArgumentException("A duty can't be merged with itself.");
            Obligation m = obligations.lockByCode(c).orElseThrow(() -> new NotFoundException("Obligation " + c));
            if (!Objects.equals(m.document.id, o.document.id)) throw new IllegalArgumentException(c + " is in another document.");
            if (m.retired()) throw new ConflictException(c + " is already retired.");
            if (m.secondCheckPending()) throw new ConflictException(c + " waits for a second check.");
            merged.add(m);
        }
        boolean riskyBefore = DutyRisk.highRisk(o);
        Map<String, FieldChange> diff = changes == null || changes.empty() ? Map.of() : applyChanges(o, index, changes, actor);
        Instant now = clock.instant();
        o.markReviewed(true, actor, now);
        o.reopenedReason = null;
        audits.cancelOpen(o.code);
        List<String> codes = merged.stream().map(m -> m.code).toList();
        ObligationReview row = recorder.record(o, index, Verdict.MERGE, reason, note, actor, diff, codes, null);
        for (Obligation m : merged) {
            audits.cancelOpen(m.code);
            recorder.record(m, index, Verdict.MERGE, reason, "Merged into " + o.code + ".", actor, Map.of(), List.of(o.code), null);
            retireByEditor(m, Obligation.RETIRED_MERGED, List.of(o.code), "merge", actor);
        }
        boolean risky = riskyBefore || DutyRisk.highRisk(o);
        // Merging a high-risk duty away takes it out of the register, as a reject does, so another editor checks it.
        boolean riskyAway = merged.stream().anyMatch(DutyRisk::highRisk);
        List<DutyEdit.MeaningChange> meaning = DutyEdit.meaningChanges(diff);
        String wait = SecondCheckPolicy.waitFor(diff.isEmpty() && !riskyAway ? Verdict.ACCEPT : Verdict.EDIT, risky,
                audits.modeFor(o.dutyType), !meaning.isEmpty() || riskyAway);
        if (wait != null) {
            o.awaitSecondCheck(wait, actor, now);
            String why = riskyAway && meaning.isEmpty() ? "it takes a high-risk duty out of the register"
                    : SecondCheckPolicy.waitWords(wait, meaning);
            return new Outcome(row.id, List.of(), codes, "Merged. It waits for a second check by another editor because " + why
                    + ". If the second check fails, the merged duties come back.");
        }
        audits.maybeSample(o, row, risky);
        return new Outcome(row.id, List.of(), codes, "Merged " + codes.size() + (codes.size() == 1 ? " duty" : " duties") + " into this one.");
    }

    private Outcome takeBack(Obligation o, ParagraphIndex index, String reason, String note, String actor) {
        audits.cancelOpen(o.code);
        boolean restored = o.retired();
        if (restored) {
            o.retiredAt = null;
            o.retiredReason = null;
            rejections.withdraw(o.code, clock.instant());
            changeLog.added(o, o.document, actor);
        }
        boolean wasChecked = o.reviewState == ReviewState.REVIEWED;
        o.markReviewed(false, null, null);
        ObligationReview row = recorder.record(o, index, Verdict.TAKE_BACK, reason, note, actor, Map.of(), List.of(), null);
        if (wasChecked) changeLog.reviewed(o, actor, false);
        return new Outcome(row.id, List.of(), List.of(), restored ? "Taken back: the duty is in the register again, to check."
                : "Taken back: the duty is to check again.");
    }

    private Outcome secondCheck(Obligation o, ParagraphIndex index, boolean pass, String reason, String note, String actor) {
        String waited = o.secondCheckReason;
        Verdict v = pass ? Verdict.SECOND_CHECK_PASS : Verdict.SECOND_CHECK_FAIL;
        // The verdict that waited: a failed merge brings back the duties it retired.
        ObligationReview waitedRow = pass ? null : reviews.findFirstByObligationCodeOrderByAtDescIdDesc(o.code).orElse(null);
        ObligationReview row = recorder.record(o, index, v, reason, note, actor, Map.of(), List.of(), null);
        if (pass) {
            o.clearSecondCheck();
            if ("reject".equals(waited)) {
                retireByEditor(o, Obligation.RETIRED_REJECTED, List.of(), "reject", actor);
                return new Outcome(row.id, List.of(), List.of(o.code), "Second check passed: the duty is retired, and the AI won't add it back.");
            }
            return new Outcome(row.id, List.of(), List.of(), "Second check passed.");
        }
        o.markReviewed(false, null, null);
        o.reopenedReason = "second_check_failed";
        List<String> restored = waitedRow != null && Verdict.MERGE.value.equals(waitedRow.verdict)
                ? undoMerge(o, waitedRow, reason, actor) : List.of();
        return new Outcome(row.id, List.of(), List.of(), "reject".equals(waited) ? "Second check failed: the duty stays, to check again."
                : !restored.isEmpty() ? "Second check failed: the merge is undone, and " + String.join(", ", restored) + " are back, to check."
                : "Second check failed: the duty is back in the queue.");
    }

    /** The duties a merge into {@code kept} retired, back in the register to check, with a take-back row each. */
    private List<String> undoMerge(Obligation kept, ObligationReview merge, String reason, String actor) {
        List<String> out = new ArrayList<>();
        Instant now = clock.instant();
        for (String c : merge.relatedCodes == null ? List.<String>of() : merge.relatedCodes) {
            Obligation m = obligations.findByCode(c).orElse(null);
            if (m == null || !Obligation.RETIRED_MERGED.equals(m.retiredReason) || !m.replacedBy.contains(kept.code)) continue;
            m.retiredAt = null;
            m.retiredReason = null;
            m.replacedBy = new ArrayList<>();
            m.markReviewed(false, null, null);
            m.reopenedReason = "second_check_failed";
            rejections.withdraw(m.code, now);
            recorder.record(m, ParagraphIndex.of(m.document), Verdict.TAKE_BACK, reason,
                    "The merge into " + kept.code + " failed its second check.", actor, Map.of(), List.of(kept.code), null);
            changeLog.added(m, m.document, actor);
            out.add(m.code);
        }
        return out;
    }

    // ---------- helpers ----------

    /**
     * Applies an editor's changes, locks the changed fields, records them in the register's change log and works out
     * the checks again. Returns what changed.
     */
    private Map<String, FieldChange> applyChanges(Obligation o, ParagraphIndex index, DutyEdit.Changes c, String actor) {
        Map<String, FieldChange> diff = DutyEdit.diff(o, c);
        if (diff.isEmpty()) return diff;
        // The AI checker's answer was about the older words (its history stays in obligation_check).
        if (diff.containsKey(LockedFields.TITLE) || diff.containsKey(LockedFields.PLAIN) || diff.containsKey(LockedFields.DUE)
                || diff.containsKey(LockedFields.PARA)) { o.aiCheck = null; o.aiCheckAt = null; }
        ObligationText before = ObligationText.of(o);
        DutyClassification sortedBefore = o.classification();
        if (diff.containsKey(LockedFields.TITLE)) o.title = diff.get(LockedFields.TITLE).now();
        if (diff.containsKey(LockedFields.PLAIN)) o.plain = diff.get(LockedFields.PLAIN).now();
        Set<String> locked = new LinkedHashSet<>(diff.keySet());
        if (diff.containsKey(LockedFields.PARA)) {
            String para = diff.get(LockedFields.PARA).now();
            checkCitation(index, para);
            o.para = para;
            placeQuote(o, index);
            if (!diff.containsKey(LockedFields.ADDRESS)) {
                String before1 = o.address;
                o.address = index.resolveAll(para).stream().filter(r -> r.status() == ParagraphIndex.Status.FOUND)
                        .map(ParagraphIndex.Resolution::address).filter(a -> a.length() <= Obligation.ADDRESS_MAX).findFirst().orElse(null);
                if (!Objects.equals(before1, o.address)) diff.put(LockedFields.ADDRESS, new FieldChange(before1, o.address));
            }
            locked.add(LockedFields.ADDRESS);
        }
        if (diff.containsKey(LockedFields.ADDRESS) && c.address() != null) o.address = diff.get(LockedFields.ADDRESS).now();
        if (diff.containsKey(LockedFields.DUE) || diff.containsKey(LockedFields.PARA)) {
            String due = diff.containsKey(LockedFields.DUE) ? diff.get(LockedFields.DUE).now() : o.dueText;
            o.applyDueRule(DueRuleParser.parse(due, o.title, o.plain, o.para));
            o.dueAiCheckedAt = clock.instant(); // the AI due pass leaves an editor's due alone
        }
        if (diff.containsKey(LockedFields.DUTY_TYPE) || diff.containsKey(LockedFields.FUNCTIONS)) {
            DutyClassification next = DutyClassification.require(
                    c.dutyType() != null ? c.dutyType() : sortedBefore == null ? null : sortedBefore.type().dbValue(),
                    c.functions() != null ? c.functions() : sortedBefore == null ? List.of() : sortedBefore.functionValues());
            o.classify(next, ClassifiedBy.EDITOR);
            locked.add(LockedFields.DUTY_TYPE);
            locked.add(LockedFields.FUNCTIONS);
        }
        if (diff.containsKey(LockedFields.BEARER)) {
            o.bearer = diff.get(LockedFields.BEARER).now();
            o.bearerFrom = "editor";
        }
        o.lockedFields = LockedFields.with(o.lockedFields, locked);
        InForceDates.apply(o, InForceDates.of(o.document));
        ObligationChecks.refresh(o, new CitedText(List.of(index)), !index.isEmpty(), index.numbersRepeatAcrossChapters(), clock.instant());
        Map<String, FieldChange> logged = new LinkedHashMap<>(before.changesTo(ObligationText.of(o)));
        if (o.classification() != null && !Objects.equals(sortedBefore, o.classification()))
            logged.putAll(DutyClassification.changes(sortedBefore, o.classification()));
        changeLog.changed(o, o.document, actor, logged);
        return diff;
    }

    /** A citation must name a paragraph of RBI's stored text, when it is stored. */
    private static void checkCitation(ParagraphIndex index, String para) {
        if (index.isEmpty()) return;
        boolean found = index.resolveAll(para).stream().anyMatch(r -> r.status() == ParagraphIndex.Status.FOUND
                || r.status() == ParagraphIndex.Status.CHAPTER || r.status() == ParagraphIndex.Status.INTRO);
        if (!found) throw new IllegalArgumentException("Paragraph " + para + " isn't in RBI's stored text of this document, or fits more than one chapter.");
    }

    /**
     * A new citation for an AI duty takes its quote from the paragraph it now cites, when RBI's text is stored; the quote
     * from the old paragraph would be wrong. Without stored text the stored quote stays, to be checked later.
     */
    private void placeQuote(Obligation o, ParagraphIndex index) {
        if (index.isEmpty()) return;
        if (!Obligation.SOURCE_AI.equals(o.source)) {
            // An editor's own quote is shown only while it is word for word in the paragraph it now cites.
            o.quoteVerified = o.quote != null && QuoteVerifier.verify(o.quote, index.sourcesFor(o.para)) == QuoteVerifier.Result.VERIFIED;
            return;
        }
        QuoteAnchor.Anchor a = QuoteAnchor.anchor(List.of(index), o.para, null, null, o.title, o.plain);
        if (a.outcome() == QuoteAnchor.Outcome.PARAGRAPH) {
            o.applyAnchor(a, clock.instant());
            o.quoteVerified = true;
        } else {
            o.quote = null; o.quoteVerified = false;
            o.quoteStart = null; o.quoteEnd = null; o.quotePara = null; o.quoteSourceSha = null; o.quoteAnchor = null; o.clearClause();
        }
        o.awaitingReanchor = false;
    }

    private void retireByEditor(Obligation o, String why, List<String> replacedBy, String memory, String actor) {
        Instant now = clock.instant();
        o.retiredAt = now;
        o.retiredReason = why;
        o.replacedBy = new ArrayList<>(replacedBy);
        o.clearSecondCheck();
        rejections.remember(o, memory, actor, now);
        changeLog.retired(o, o.document, actor, java.time.LocalDate.now(clock));
    }

    private record Created(Obligation o, ObligationReview row) {}

    /** A new editor duty, marked checked by {@code actor} (or waiting for a second check), with its "add" row. */
    private Created create(Document d, ParagraphIndex index, NewDuty n, Obligation from, String actor, String reason, String note,
                           int sortOrder) {
        if (n == null || n.title() == null || n.title().isBlank()) throw new IllegalArgumentException("Every new duty needs a title.");
        String title = n.title().strip();
        if (title.length() > DutyEdit.MAX_TITLE) throw new IllegalArgumentException("Keep the title under 400 characters.");
        String para = n.para() != null && !n.para().isBlank() ? n.para().strip() : from == null ? null : from.para;
        if (para == null) throw new IllegalArgumentException("Say which paragraph sets the new duty.");
        if (para.length() > 60) throw new IllegalArgumentException("Keep the citation under 60 characters.");
        checkCitation(index, para);
        Obligation o = new Obligation();
        o.code = nextEditorCode(d);
        o.document = d;
        o.source = Obligation.SOURCE_EDITOR;
        o.title = title;
        o.plain = DutyEdit.blankToNull(n.plain());
        o.para = para;
        o.quote = DutyEdit.blankToNull(n.quote());
        if (o.quote != null) {
            o.quoteVerified = QuoteVerifier.verify(o.quote, index.sourcesFor(para)) == QuoteVerifier.Result.VERIFIED;
            if (!index.isEmpty() && !o.quoteVerified)
                throw new IllegalArgumentException("The quote isn't word for word in RBI's stored text of paragraph " + para + ".");
        }
        o.address = index.resolveAll(para).stream().filter(r -> r.status() == ParagraphIndex.Status.FOUND)
                .map(ParagraphIndex.Resolution::address).filter(a -> a.length() <= Obligation.ADDRESS_MAX).findFirst().orElse(null);
        o.applyDueRule(DueRuleParser.parse(DutyEdit.blankToNull(n.dueText()), o.title, o.plain, para));
        o.dueAiCheckedAt = clock.instant();
        if (n.dutyType() != null) o.classify(DutyClassification.require(n.dutyType(), n.functions() == null ? List.of() : n.functions()), ClassifiedBy.EDITOR);
        else if (from != null && from.classification() != null) o.classify(from.classification(), ClassifiedBy.EDITOR);
        o.penalisedTheme = from != null && from.penalisedTheme;
        if (from != null) {
            o.applicability = from.applicability == null ? null : from.applicability.deepCopy();
            o.applicabilityFrom = from.applicabilityFrom;
        } else {
            o.applicability = d.applicability == null ? null : d.applicability.deepCopy();
        }
        o.sortOrder = sortOrder;
        // An editor adds a duty because it is the entity's: the bearer is the editor's.
        o.bearerFrom = "editor";
        InForceDates.apply(o, InForceDates.of(d));
        o.lockedFields = new ArrayList<>(LockedFields.ALL);
        Instant now = clock.instant();
        o.markReviewed(true, actor, now);
        obligations.save(o);
        changeLog.added(o, d, actor);
        ObligationReview row = recorder.record(o, index, Verdict.ADD, reason, note, actor, Map.of(), from == null ? List.of() : List.of(from.code), null);
        boolean risky = DutyRisk.highRisk(o);
        String wait = SecondCheckPolicy.waitFor(Verdict.ADD, risky, audits.modeFor(o.dutyType), false);
        if (wait != null) o.awaitSecondCheck(wait, actor, now);
        else audits.maybeSample(o, row, risky);
        return new Created(o, row);
    }

    /** "ed-<document>-n" with the next unused n for the document. */
    private String nextEditorCode(Document d) {
        String prefix = "ed-" + d.code + "-";
        int max = 0;
        for (Obligation o : obligations.findByDocumentOrderBySortOrder(d)) {
            if (o.code == null || !o.code.startsWith(prefix)) continue;
            Matcher m = CODE_NUMBER.matcher(o.code);
            if (m.find()) max = Math.max(max, Integer.parseInt(m.group(1)));
        }
        String c = prefix + (max + 1);
        return c.length() <= 60 ? c : c.substring(0, 60 - ("-" + (max + 1)).length()) + "-" + (max + 1);
    }

    private void log(String actor, Verdict v, Obligation o, String reason) {
        ObjectNode detail = json.createObjectNode().put("title", o.title).put("document", o.document.code).put("verdict", v.value);
        if (reason != null) detail.put("reason", reason);
        auditLog.save(AuditLog.of(actor, "verdict_" + v.value, "obligation", o.code, detail));
    }

    /** The duty's whole review record, newest first, with its AI checker answers. */
    public record History(String code, List<String> lockedFields, ReviewQueue.SecondCheckView secondCheck, String retiredReason,
                          List<String> replacedBy, List<HistoryItem> items, List<ReviewQueue.AiCheckView> aiChecks) {}

    public record HistoryItem(long id, String verdict, String reasonCode, String reasonLabel, String note, String actor, Instant at,
                              String textSha, String aiLineSha, com.fasterxml.jackson.databind.JsonNode changes, List<String> relatedCodes,
                              String batchId) {}

    @Transactional(readOnly = true)
    public History history(String code, List<ReviewQueue.AiCheckView> checks) {
        Obligation o = obligations.findByCode(code).orElseThrow(() -> new NotFoundException("Obligation " + code));
        List<HistoryItem> items = reviews.findByObligationCodeOrderByAtDescIdDesc(code).stream()
                .map(r -> new HistoryItem(r.id, r.verdict, r.reasonCode, ReasonCode.labelOf(r.reasonCode), r.note, r.actor, r.at,
                        r.textSha, r.aiLineSha, r.changes == null ? json.createObjectNode() : r.changes,
                        r.relatedCodes == null ? List.of() : r.relatedCodes, r.batchId)).toList();
        ReviewQueue.SecondCheckView sc = o.secondCheckPending()
                ? new ReviewQueue.SecondCheckView(o.secondCheck, o.secondCheckReason, o.secondCheckFrom, o.secondCheckAt) : null;
        return new History(o.code, List.copyOf(o.lockedFields), sc, o.retiredReason, List.copyOf(o.replacedBy), items, checks);
    }
}
