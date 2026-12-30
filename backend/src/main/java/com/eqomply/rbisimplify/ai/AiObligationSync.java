package com.eqomply.rbisimplify.ai;

import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.obligation.*;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Brings a document's AI obligations in line with a new AI reading without losing their codes: a duty found again
 * keeps its code and records what changed; a duty no longer found is retired; a new duty gets the next unused code.
 * Every change goes to the register's change log.
 * <p>
 * An editor's work stands ({@link RejectionMemory}): fields an editor changed are locked and never overwritten, a duty
 * with locked fields is matched by the AI's own title and citation, a duty an editor edited or checked is never retired
 * by a reading that misses it, a reject waiting for its second check is left alone, a checked duty's bearer is not moved
 * out of the register by the rules, and a new duty an editor already rejected, split or merged away is not added back.
 */
@Component
public class AiObligationSync {
    static final String ACTOR = "ai";
    private static final Pattern CODE_NUMBER = Pattern.compile("-(\\d+)$");

    private final ObligationRepository obligations;
    private final ObligationChangeLog changeLog;
    private final Clock clock;
    private final ObligationRejections rejections;

    @org.springframework.beans.factory.annotation.Autowired
    public AiObligationSync(ObligationRepository obligations, ObligationChangeLog changeLog, Clock clock, ObligationRejections rejections) {
        this.obligations = obligations; this.changeLog = changeLog; this.clock = clock; this.rejections = rejections;
    }

    /** No memory of rejected duties: for unit tests that build the sync by hand. */
    public AiObligationSync(ObligationRepository obligations, ObligationChangeLog changeLog, Clock clock) {
        this(obligations, changeLog, clock, null);
    }

    /**
     * One duty from the AI, already checked to cite paragraphs that exist. {@code quote} is the exact sentence that sets
     * it, placed by {@code anchor} ({@link QuoteAnchor}); without an anchor, {@code quote} is checked the older way,
     * against the whole cited text. {@code dutyType} and {@code functions} are the AI's own sorting, kept only when every
     * value is known.
     */
    public record Duty(String title, String plain, String para, String quote, String dueText, String dutyType, List<String> functions,
                       QuoteAnchor.Anchor anchor, String bearer) {
        public Duty(String title, String plain, String para, String quote, String dueText, String dutyType, List<String> functions) {
            this(title, plain, para, quote, dueText, dutyType, functions, null, null);
        }

        /** The bearer left to the rules. */
        public Duty(String title, String plain, String para, String quote, String dueText, String dutyType, List<String> functions,
                    QuoteAnchor.Anchor anchor) {
            this(title, plain, para, quote, dueText, dutyType, functions, anchor, null);
        }
    }

    /**
     * How many obligations were added, changed, kept as they were and retired; {@code keptEdited}: duties an editor
     * worked on (locked fields, checked, or a reject waiting for its second check) this reading didn't find, kept rather
     * than retired; {@code notAddedBack}: new duties left out
     * because an editor had rejected, split or merged them away.
     */
    public record Result(int added, int changed, int unchanged, int retired, int keptEdited, int notAddedBack) {
        public Result(int added, int changed, int unchanged, int retired) { this(added, changed, unchanged, retired, 0, 0); }
    }

    public Result sync(Document d, List<Duty> duties, ParagraphIndex index) {
        List<Obligation> all = obligations.findByDocumentOrderBySortOrder(d);
        List<Obligation> current = all.stream().filter(o -> Obligation.SOURCE_AI.equals(o.source) && !o.retired()).toList();
        // An edited duty is known by what the AI called it, not by the editor's words.
        var matches = ObligationMatcher.match(current, o -> ObligationMatcher.Key.of(o.aiTitle != null ? o.aiTitle : o.title,
                        o.aiPara != null ? o.aiPara : o.para),
                duties, x -> ObligationMatcher.Key.of(x.title(), x.para()));
        List<RejectionMemory.Fingerprint> memory = rejections == null || d.id == null ? List.of() : rejections.forDocument(d.id);
        int next = highestNumber(d, all) + 1;
        InForceDates.DocumentDates dates = InForceDates.of(d);
        int position = 0, added = 0, changed = 0, unchanged = 0, retired = 0, keptEdited = 0, notAddedBack = 0;
        for (var m : matches) {
            // A reject waiting for its second check is the editor's call: the reading neither changes nor retires the duty.
            if (m.existing() != null && waitsForReject(m.existing())) {
                if (m.incoming() == null) keptEdited++; else { position++; unchanged++; }
                continue;
            }
            if (m.incoming() == null) {
                if (editorWork(m.existing())) { keptEdited++; continue; }
                retire(m.existing(), d);
                retired++;
                continue;
            }
            if (m.existing() == null && RejectionMemory.remembered(RejectionMemory.Fingerprint.of(m.incoming().para(), m.incoming().title()), memory)) {
                notAddedBack++;
                continue;
            }
            position++;
            if (m.existing() == null) {
                Obligation o = new Obligation();
                o.code = code(d, next++);
                o.document = d;
                o.source = Obligation.SOURCE_AI;
                apply(o, m.incoming(), d, index, position, dates);
                obligations.save(o);
                changeLog.added(o, d, ACTOR);
                added++;
            } else if (update(m.existing(), m.incoming(), d, index, position, dates)) {
                changed++;
            } else {
                unchanged++;
            }
        }
        return new Result(added, changed, unchanged, retired, keptEdited, notAddedBack);
    }

    /**
     * An editor has worked on it: a field is locked, or it is checked (or waits for a second check). A reading that
     * doesn't find it again keeps it rather than retiring it; only an editor takes it out.
     */
    static boolean editorWork(Obligation o) {
        return !o.lockedFields.isEmpty() || o.reviewState == ReviewState.REVIEWED || o.secondCheckPending();
    }

    /** An editor rejected it and the reject waits for a second editor ({@link Obligation#secondCheckReason} "reject"). */
    static boolean waitsForReject(Obligation o) {
        return o.secondCheckPending() && "reject".equals(o.secondCheckReason);
    }

    /** True when a reader would see a difference. A reviewed obligation whose words changed needs checking again. */
    private boolean update(Obligation o, Duty duty, Document d, ParagraphIndex index, int position, InForceDates.DocumentDates dates) {
        ObligationText before = ObligationText.of(o);
        DueRule dueBefore = o.dueRule();
        DutyClassification sortedBefore = o.classification();
        apply(o, duty, d, index, position, dates);
        // A new reading that sets the due or the sorting afresh may undo what the AI due and duty type pass kept,
        // so that pass asks about the duty again.
        if (!Objects.equals(dueBefore, o.dueRule()) || !Objects.equals(sortedBefore, o.classification())) o.dueAiCheckedAt = null;
        Map<String, ObligationText.FieldChange> diff = before.changesTo(ObligationText.of(o));
        if (diff.isEmpty()) return false;
        // Also ends any wait for a second check: that check was about the older words. So is the AI checker's answer.
        if (o.reviewState == ReviewState.REVIEWED || o.secondCheckPending()) o.markReviewed(false, null, null);
        o.aiCheck = null; o.aiCheckAt = null;
        changeLog.changed(o, d, ACTOR, diff);
        return true;
    }

    private void retire(Obligation o, Document d) {
        o.retiredAt = clock.instant();
        changeLog.retired(o, d, ACTOR, LocalDate.now(clock));
    }

    /** Writes the AI's reading onto {@code o}, leaving every field an editor locked as the editor left it. */
    private void apply(Obligation o, Duty duty, Document d, ParagraphIndex index, int position, InForceDates.DocumentDates dates) {
        o.aiTitle = duty.title();
        o.aiPara = duty.para();
        if (!o.locked(LockedFields.TITLE)) o.title = duty.title();
        if (!o.locked(LockedFields.PLAIN)) o.plain = duty.plain();
        // A citation an editor set keeps its own quote and placing: the AI's quote is from the paragraph it cites.
        boolean citationLocked = o.locked(LockedFields.PARA);
        String addressBefore = o.address;
        if (!citationLocked) {
            o.para = duty.para();
            o.quote = duty.quote();
            o.quoteVerified = QuoteVerifier.verify(duty.quote(), index.sourcesFor(duty.para())) == QuoteVerifier.Result.VERIFIED;
        }
        if (!o.locked(LockedFields.DUE)) {
            o.steps = new ArrayList<>(DueRuleParser.takeDueStep(o.steps).otherSteps());
            o.applyDueRule(DueRuleParser.parse(duty.dueText(), o.title, o.plain, o.para));
        }
        if (!citationLocked) {
            if (duty.anchor() != null) o.applyAnchor(duty.anchor(), clock.instant());
            else {
                // Not placed this time: an older reading's offsets would point at another quote, so they go.
                o.quoteStart = null; o.quoteEnd = null; o.quotePara = null; o.quoteSourceSha = null; o.quoteAnchor = null; o.clearClause();
                o.citationAmbiguous = false;
                o.address = index.resolveAll(duty.para()).stream().filter(r -> r.status() == ParagraphIndex.Status.FOUND)
                        .map(ParagraphIndex.Resolution::address).filter(a -> a.length() <= Obligation.ADDRESS_MAX).findFirst().orElse(null);
            }
            // The quote is placed afresh by this reading, so nothing from an older placing holds it back.
            o.awaitingReanchor = false;
        }
        if (citationLocked || o.locked(LockedFields.ADDRESS)) o.address = addressBefore;
        // Who must do it: the rules on RBI's sentence, else the AI's answer. An editor's bearer stands.
        // A duty an editor checked as the entity's stays in the register until an editor says otherwise.
        if (!o.locked(LockedFields.BEARER) && !"editor".equals(o.bearerFrom)) {
            String sentence = o.quoteSentence();
            String byRules = BearerRules.of(sentence);
            String decided = BearerRules.decide(sentence, duty.bearer());
            boolean checkedAsEntity = (o.reviewState == ReviewState.REVIEWED || o.secondCheckPending()) && o.entityDuty();
            if (!(checkedAsEntity && !BearerRules.ENTITY.equals(decided))) {
                o.bearer = decided;
                o.bearerFrom = !BearerRules.ENTITY.equals(byRules) || BearerRules.known(duty.bearer()) == null ? "rules" : "ai";
            }
        }
        ObligationChecks.refresh(o, new CitedText(List.of(index)), !index.isEmpty(), index.numbersRepeatAcrossChapters(), clock.instant());
        // An editor's rule for who the duty covers stands until an editor changes it.
        if (o.applicabilityFrom == ApplicabilityFrom.INHERITED) o.applicability = d.applicability == null ? null : d.applicability.deepCopy();
        o.sortOrder = 1000 + position;
        InForceDates.apply(o, dates);
        // An editor's sorting stands until an editor changes it.
        if (o.classifiedBy != ClassifiedBy.EDITOR && !o.locked(LockedFields.DUTY_TYPE) && !o.locked(LockedFields.FUNCTIONS)) {
            DutyClassifier.Sorted sorted = DutyClassifier.sortAiDuty(duty.dutyType(), duty.functions(), o.title, o.plain,
                    o.quoteVerified ? o.quote : null);
            o.classify(sorted.classification(), sorted.by());
        }
    }

    /** The highest n in "ai-<document>-n" ever used for this document, retired obligations included. */
    static int highestNumber(Document d, List<Obligation> all) {
        String prefix = "ai-" + d.code + "-";
        int max = 0;
        for (Obligation o : all) {
            if (o.code == null || !o.code.startsWith(prefix)) continue;
            Matcher m = CODE_NUMBER.matcher(o.code);
            if (m.find()) max = Math.max(max, Integer.parseInt(m.group(1)));
        }
        return max;
    }

    private static String code(Document d, int n) {
        String c = "ai-" + d.code + "-" + n;
        return c.length() <= 60 ? c : c.substring(0, 60 - ("-" + n).length()) + "-" + n;
    }
}
