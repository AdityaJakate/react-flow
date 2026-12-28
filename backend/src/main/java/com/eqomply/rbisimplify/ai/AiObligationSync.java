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
 */
@Component
public class AiObligationSync {
    static final String ACTOR = "ai";
    private static final Pattern CODE_NUMBER = Pattern.compile("-(\\d+)$");

    private final ObligationRepository obligations;
    private final ObligationChangeLog changeLog;
    private final Clock clock;

    public AiObligationSync(ObligationRepository obligations, ObligationChangeLog changeLog, Clock clock) {
        this.obligations = obligations; this.changeLog = changeLog; this.clock = clock;
    }

    /**
     * One duty from the AI, already checked to cite paragraphs that exist. {@code quote} is the exact sentence that sets
     * it, placed by {@code anchor} ({@link QuoteAnchor}); without an anchor, {@code quote} is checked the older way,
     * against the whole cited text. {@code dutyType} and {@code functions} are the AI's own sorting, kept only when every
     * value is known.
     */
    public record Duty(String title, String plain, String para, String quote, String dueText, String dutyType, List<String> functions,
                       QuoteAnchor.Anchor anchor) {
        public Duty(String title, String plain, String para, String quote, String dueText, String dutyType, List<String> functions) {
            this(title, plain, para, quote, dueText, dutyType, functions, null);
        }
    }

    /** How many obligations were added, changed, kept as they were and retired. */
    public record Result(int added, int changed, int unchanged, int retired) {}

    public Result sync(Document d, List<Duty> duties, ParagraphIndex index) {
        List<Obligation> all = obligations.findByDocumentOrderBySortOrder(d);
        List<Obligation> current = all.stream().filter(o -> Obligation.SOURCE_AI.equals(o.source) && !o.retired()).toList();
        var matches = ObligationMatcher.match(current, o -> ObligationMatcher.Key.of(o.title, o.para),
                duties, x -> ObligationMatcher.Key.of(x.title(), x.para()));
        int next = highestNumber(d, all) + 1;
        int position = 0, added = 0, changed = 0, unchanged = 0, retired = 0;
        for (var m : matches) {
            if (m.incoming() == null) {
                retire(m.existing(), d);
                retired++;
                continue;
            }
            position++;
            if (m.existing() == null) {
                Obligation o = new Obligation();
                o.code = code(d, next++);
                o.document = d;
                o.source = Obligation.SOURCE_AI;
                apply(o, m.incoming(), d, index, position);
                obligations.save(o);
                changeLog.added(o, d, ACTOR);
                added++;
            } else if (update(m.existing(), m.incoming(), d, index, position)) {
                changed++;
            } else {
                unchanged++;
            }
        }
        return new Result(added, changed, unchanged, retired);
    }

    /** True when a reader would see a difference. A reviewed obligation whose words changed needs checking again. */
    private boolean update(Obligation o, Duty duty, Document d, ParagraphIndex index, int position) {
        ObligationText before = ObligationText.of(o);
        DueRule dueBefore = o.dueRule();
        DutyClassification sortedBefore = o.classification();
        apply(o, duty, d, index, position);
        // A new reading that sets the due or the sorting afresh may undo what the AI due and duty type pass kept,
        // so that pass asks about the duty again.
        if (!Objects.equals(dueBefore, o.dueRule()) || !Objects.equals(sortedBefore, o.classification())) o.dueAiCheckedAt = null;
        Map<String, ObligationText.FieldChange> diff = before.changesTo(ObligationText.of(o));
        if (diff.isEmpty()) return false;
        if (o.reviewState == ReviewState.REVIEWED) o.markReviewed(false, null, null);
        changeLog.changed(o, d, ACTOR, diff);
        return true;
    }

    private void retire(Obligation o, Document d) {
        o.retiredAt = clock.instant();
        changeLog.retired(o, d, ACTOR, LocalDate.now(clock));
    }

    private void apply(Obligation o, Duty duty, Document d, ParagraphIndex index, int position) {
        o.para = duty.para();
        o.title = duty.title();
        o.plain = duty.plain();
        o.quote = duty.quote();
        o.quoteVerified = QuoteVerifier.verify(duty.quote(), index.sourcesFor(duty.para())) == QuoteVerifier.Result.VERIFIED;
        o.steps = new ArrayList<>(DueRuleParser.takeDueStep(o.steps).otherSteps());
        o.applyDueRule(DueRuleParser.parse(duty.dueText(), duty.title(), duty.plain(), duty.para()));
        if (duty.anchor() != null) o.applyAnchor(duty.anchor(), clock.instant());
        else {
            // Not placed this time: an older reading's offsets would point at another quote, so they go.
            o.quoteStart = null; o.quoteEnd = null; o.quotePara = null; o.quoteSourceSha = null; o.quoteAnchor = null;
            o.citationAmbiguous = false;
            o.address = index.resolveAll(duty.para()).stream().filter(r -> r.status() == ParagraphIndex.Status.FOUND)
                    .map(ParagraphIndex.Resolution::address).filter(a -> a.length() <= Obligation.ADDRESS_MAX).findFirst().orElse(null);
        }
        // The quote is placed afresh by this reading, so nothing from an older placing holds it back.
        o.awaitingReanchor = false;
        ObligationChecks.refresh(o, new CitedText(List.of(index)), !index.isEmpty(), index.numbersRepeatAcrossChapters(), clock.instant());
        // An editor's rule for who the duty covers stands until an editor changes it.
        if (o.applicabilityFrom != ApplicabilityFrom.EDITOR) o.applicability = d.applicability == null ? null : d.applicability.deepCopy();
        o.sortOrder = 1000 + position;
        // An editor's sorting stands until an editor changes it.
        if (o.classifiedBy != ClassifiedBy.EDITOR) {
            DutyClassifier.Sorted sorted = DutyClassifier.sortAiDuty(duty.dutyType(), duty.functions(), duty.title(), duty.plain(),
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
