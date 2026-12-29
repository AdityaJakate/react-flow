package com.eqomply.rbisimplify.review;

import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.document.ParagraphVersions;
import com.eqomply.rbisimplify.document.ParagraphVersionsChanged.Change;
import com.eqomply.rbisimplify.document.StoredVersion;
import com.eqomply.rbisimplify.document.VersionTimeline;
import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.eqomply.rbisimplify.obligation.*;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * What a document's duties do when the current text of their paragraphs changes (E3). A duty whose sentence is still
 * there word for word is placed again on the new text and keeps its check. A duty whose sentence is gone or changed
 * goes back to "to check": a checked one gets a review row (verdict reopen, reason rbi_text_changed or
 * amendment_applied), and its label drops. A duty whose every cited paragraph was deleted is retired (reason amended)
 * on the day the deletion takes effect. Editors' locked words are never touched. Runs inside the caller's transaction.
 */
@Service
public class DutyTextFollowUp {
    public static final String ACTOR_RBI_TEXT = "rbi-text";

    private final ObligationRepository obligations;
    private final DocumentRepository documents;
    private final ReviewRecorder recorder;
    private final ObligationChangeLog changeLog;
    private final ReviewAudits audits;
    private final CitedTextReader citedText;
    private final Clock clock;

    public DutyTextFollowUp(ObligationRepository obligations, DocumentRepository documents, ReviewRecorder recorder,
                            ObligationChangeLog changeLog, ReviewAudits audits, CitedTextReader citedText, Clock clock) {
        this.obligations = obligations; this.documents = documents; this.recorder = recorder; this.changeLog = changeLog;
        this.audits = audits; this.citedText = citedText; this.clock = clock;
    }

    /** What following one document's text change did. {@code retired}: duties retired, with the day and the cause. */
    public record Report(int reanchored, int reopened, int unchecked, List<Retired> retired) {}

    /** A duty retired because its paragraph was deleted: from {@code on}, by {@code cause} ("amendment:x" or "import"). */
    public record Retired(String code, LocalDate on, String cause) {}

    /**
     * @param changes the paragraphs whose current text changed, each with who made the change
     */
    public Report follow(long documentId, List<ParagraphVersions.Synced> changes) {
        if (changes.isEmpty()) return new Report(0, 0, 0, List.of());
        Document d = documents.findById(documentId).orElseThrow();
        Map<String, ParagraphVersions.Synced> changedKeys = new HashMap<>();
        Map<String, ParagraphVersions.Synced> deletedKeys = new HashMap<>();
        for (ParagraphVersions.Synced s : changes) {
            String key = ParagraphIndex.key(s.change().no());
            if (key.isEmpty()) continue;
            (Change.DELETED.equals(s.change().kind()) ? deletedKeys : changedKeys).putIfAbsent(key, s);
        }
        ParagraphIndex index = ParagraphIndex.of(d);
        CitedText text = citedText.open().of(d.id);
        Instant now = clock.instant();
        int reanchored = 0, reopened = 0, unchecked = 0;
        List<Retired> retired = new ArrayList<>();
        for (Obligation o : obligations.findByDocumentOrderBySortOrder(d)) {
            if (o.retired()) continue;
            List<String> cited = citedKeys(o);
            ParagraphVersions.Synced hit = null;
            boolean anyLeft = false;
            for (String k : cited) {
                if (changedKeys.containsKey(k)) hit = hit == null ? changedKeys.get(k) : hit;
                else if (deletedKeys.containsKey(k)) hit = hit == null ? deletedKeys.get(k) : hit;
                if (!deletedKeys.containsKey(k)) anyLeft = true;
            }
            if (hit == null) continue;
            // Retired only when no paragraph it cites is still stored: a deleted "2" of one chapter is not the "2" of another.
            if (!anyLeft && !cited.isEmpty() && !citesStoredParagraph(o, index)) {
                ParagraphVersions.Synced del = deletedKeys.get(cited.get(0));
                retire(o, d, del, now);
                retired.add(new Retired(o.code, del.change().on(), del.cause()));
                continue;
            }
            String reason = reasonOf(hit.cause());
            String sentence = o.quote == null ? null : o.quoteSentence();
            if (sentence != null && QuoteReanchor.stillPlaced(o, text)) continue; // its own sentence's paragraph didn't change
            if (sentence != null) {
                QuoteAnchor.Anchor a = QuoteAnchor.anchor(text.texts(), o.para, o.quote, null, o.title, o.plain);
                if (a.outcome() == QuoteAnchor.Outcome.PARAGRAPH && VersionTimeline.sameText(a.sentence(), sentence)) {
                    applyKeepingLocks(o, a, now);
                    if (!Obligation.SOURCE_AI.equals(o.source)) o.quoteVerified = true;
                    ObligationChecks.refresh(o, text, !index.isEmpty(), index.numbersRepeatAcrossChapters(), now);
                    reanchored++;
                    continue;
                }
                // The sentence is gone or reads otherwise: its placing no longer holds.
                applyKeepingLocks(o, new QuoteAnchor.Anchor(QuoteAnchor.Outcome.NOT_FOUND, null, null, null, null, null, null), now);
                o.quoteVerified = false;
                ObligationChecks.refresh(o, text, !index.isEmpty(), index.numbersRepeatAcrossChapters(), now);
            }
            if (sendBack(o, index, reason, actorOf(hit.cause()), note(hit, sentence != null))) reopened++;
            else unchecked++;
        }
        obligations.flush();
        return new Report(reanchored, reopened, unchecked, retired);
    }

    /** Places the quote again, keeping an address the editor set (only RBI's text moved, not the editor's reading of it). */
    private static void applyKeepingLocks(Obligation o, QuoteAnchor.Anchor a, Instant now) {
        String address = o.address;
        o.applyAnchor(a, now);
        if (o.locked(LockedFields.ADDRESS) || o.locked(LockedFields.PARA)) o.address = address;
    }

    /** True when a paragraph the duty cites (its citation or its quote's paragraph) is still among the stored ones. */
    static boolean citesStoredParagraph(Obligation o, ParagraphIndex index) {
        List<String> parts = new ArrayList<>();
        if (o.quotePara != null) parts.add(o.quotePara);
        if (o.para != null) parts.addAll(Arrays.asList(o.para.split("[,;]| and ")));
        for (String p : parts) {
            if (p.isBlank()) continue;
            ParagraphIndex.Status st = index.resolve(p.strip()).status();
            if (st == ParagraphIndex.Status.FOUND || st == ParagraphIndex.Status.AMBIGUOUS) return true;
        }
        return false;
    }

    /** A checked duty (or one waiting for a second check) back to "to check", with a review row; false when it wasn't checked. */
    private boolean sendBack(Obligation o, ParagraphIndex index, String reason, String actor, String note) {
        boolean checked = o.reviewState == ReviewState.REVIEWED || o.secondCheckPending();
        if (!checked) return false;
        o.markReviewed(false, null, null);
        o.reopenedReason = reason;
        audits.cancelOpen(o.code);
        recorder.record(o, index, Verdict.REOPEN, reason, note, actor, Map.of(), List.of(), null);
        changeLog.reviewed(o, actor, false);
        return true;
    }

    private void retire(Obligation o, Document d, ParagraphVersions.Synced deleted, Instant now) {
        o.retiredAt = now;
        o.retiredReason = Obligation.RETIRED_AMENDED;
        o.clearSecondCheck();
        audits.cancelOpen(o.code);
        String code = StoredVersion.amendmentCodeOf(deleted.cause());
        Document cause = code == null ? d : documents.findByCode(code).orElse(d);
        changeLog.retired(o, cause, actorOf(deleted.cause()), deleted.change().on());
    }

    /** The paragraph keys a duty cites: its citation's parts and its quote's paragraph, without chapter or clause. */
    static List<String> citedKeys(Obligation o) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        List<String> parts = new ArrayList<>();
        if (o.quotePara != null) parts.add(o.quotePara);
        if (o.para != null) parts.addAll(Arrays.asList(o.para.split("[,;]| and ")));
        for (String p : parts) {
            String k = ParagraphIndex.key(p);
            int slash = k.lastIndexOf('/');
            if (slash >= 0) k = k.substring(slash + 1).strip();
            k = k.replaceFirst("^ch(?:apter)?\\.?\\s*[ivxlc]+[a-z]?\\s*[, ]\\s*", "");
            k = k.replaceFirst("\\s*\\(.*$", "").strip();
            if (k.matches(".*\\d.*")) out.add(k);
        }
        return new ArrayList<>(out);
    }

    static String reasonOf(String cause) {
        return cause != null && cause.startsWith(StoredVersion.AMENDMENT_PREFIX) ? Obligation.REOPENED_AMENDMENT_APPLIED
                : Obligation.REOPENED_RBI_TEXT_CHANGED;
    }

    static String actorOf(String cause) {
        return cause != null && cause.startsWith(StoredVersion.AMENDMENT_PREFIX) ? cause : ACTOR_RBI_TEXT;
    }

    private static String note(ParagraphVersions.Synced s, boolean hadSentence) {
        String by = s.cause() != null && s.cause().startsWith(StoredVersion.AMENDMENT_PREFIX)
                ? "amendment " + StoredVersion.amendmentCodeOf(s.cause()) : "a new reading of RBI's page";
        String what = Change.DELETED.equals(s.change().kind()) ? "was deleted" : "changed";
        return "Para " + s.change().no() + " " + what + " from " + DueText.date(s.change().on()) + " (" + by + ")"
                + (hadSentence ? ", and the duty's sentence no longer reads the same." : ", so the duty needs checking against the new text.");
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(48)
    public static final class Description extends PartDescription {
        public Description() {
            super("text-change-follow-up", "Duties when RBI's text changes",
                    "Read RBI's page again (reread-rbi-text) and apply amendments (apply-amendments), when a paragraph's current text changes.",
                    List.of(
                            "RBI's text is never overwritten: the old text stays as the version before the new one.",
                            "A duty citing a changed paragraph whose sentence is still there word for word is placed again on the new text and keeps its check.",
                            "A duty whose sentence is gone or reads otherwise (a proviso added to it counts) goes back to \"to check\"; a checked one gets a review row saying RBI's text or an amendment changed it.",
                            "A checked duty with no sentence of its own that cites a changed paragraph goes back to \"to check\" too, because the check covered the old text.",
                            "An AI duty's label drops to AI draft, and an editor's line is shown unchecked until an editor checks it again; the editor's own words stay locked.",
                            "A duty whose every cited paragraph was deleted (and none of them is still in the text, in another chapter for instance) is retired from the day the deletion takes effect, and where it went is worked out.",
                            "When the duty's sentence is placed again, an address the editor set is kept."),
                    List.of(
                            "Duties are matched to changed paragraphs by paragraph number, so a duty citing a number used in another chapter is checked too (and keeps its check when its sentence is still there).",
                            "Only the changed document's own duties are followed; a duty of another document quoting this one is checked by the morning trust check."));
        }
    }
}
