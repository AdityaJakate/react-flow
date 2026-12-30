import type { AccuracyMeasure, AccuracyReport, AccuracyScores } from '../../api/admin';
import { countOf } from '../../api/format';
import type { GateCheck } from '../../api/types';

/** The seven hand-check measures, in the order the page lists them, with the phase 1 targets (percent). */
export const MEASURES: { key: AccuracyMeasure; label: string; what: string; target?: number }[] = [
  { key: 'recall', label: 'Recall', what: 'Hand-checked duties the register has', target: 90 },
  { key: 'precision', label: 'Precision', what: 'Register duties that are real duties', target: 95 },
  { key: 'citationAccuracy', label: 'Citation accuracy', what: 'Matched duties that cite the right paragraph', target: 98 },
  { key: 'clauseAccuracy', label: 'Clause accuracy', what: 'Matched duties whose hand-checked duty names a clause that cite that clause' },
  { key: 'spanExact', label: 'Exact span', what: 'Matched duties that quote the exact sentence' },
  { key: 'meaningKept', label: 'Meaning kept', what: 'Matched duties whose plain line keeps the meaning words' },
  { key: 'dueAgreement', label: 'Due agreement', what: 'Matched duties whose due wording agrees' },
];

export const AI_LABELLED_LINE = 'The hand-checked set was labelled by an AI compliance agent, not a person.';

/** "87.5%", "90%", or "Not measured" when there was nothing to count. */
export function percentText(n?: number | null): string {
  if (n == null || Number.isNaN(n)) return 'Not measured';
  return `${(Math.round(n * 10) / 10).toFixed(1).replace(/\.0$/, '')}%`;
}

export type TargetState = 'met' | 'below' | 'none';

/** Whether a score meets its target; 'none' when there is no target or no score. */
export function targetState(score: number | null | undefined, target?: number): TargetState {
  if (target == null || score == null) return 'none';
  return score >= target ? 'met' : 'below';
}

export const scoreOf = (scores: AccuracyScores | undefined, key: AccuracyMeasure) => scores?.[key] ?? null;

/** Whether the hand-check files say an AI labelled them. */
export function labelledByAi(r?: AccuracyReport): boolean {
  if (r?.labelledByAi != null) return r.labelledByAi;
  return !!r?.latest?.labelledBy?.some((who) => /\bAI\b/.test(who));
}

const codesOf = (codes?: string[]): Partial<GateCheck> => (codes?.length ? { codes } : {});

const zero = (key: string, label: string, value: number, extra: Partial<GateCheck> = {}): GateCheck =>
  ({ key, label, value, target: '0', met: value === 0, ...extra });

/**
 * The trust gate's checks: the server's own list when it sends one, else worked out from its trust numbers. Only
 * numbers the server sent are listed.
 */
export function gateChecks(r?: Pick<AccuracyReport, 'gate' | 'metrics'>): GateCheck[] {
  if (r?.gate?.checks?.length) return r.gate.checks;
  const m = r?.metrics;
  if (!m) return [];
  const out: GateCheck[] = [];
  if (m.liveFromNotLiveDocuments != null) out.push(zero('liveFromNotLiveDocuments', 'Duties of documents that no longer apply', m.liveFromNotLiveDocuments));
  if (m.quotesShownNotVerified != null) out.push(zero('quotesShownNotVerified', "Quotes shown that aren't checked against RBI's text", m.quotesShownNotVerified));
  if (m.quotesNotInText != null) out.push(zero('quotesNotInText', "Stored quotes not found in RBI's text", m.quotesNotInText.length));
  if (m.undatedPercent != null) {
    const target = m.undatedTargetPercent ?? 5;
    out.push({ key: 'undated', label: 'Duties with no due date', value: percentText(m.undatedPercent), target: `under ${percentText(target)}`,
      met: m.undatedOnTarget ?? m.undatedPercent < target });
  }
  if (m.ambiguousCitations != null) out.push(zero('ambiguousCitations', 'Citations that fit more than one paragraph', m.ambiguousCitations));
  if (m.hiddenQuotesAwaitingReanchor != null) out.push(zero('hiddenQuotesAwaitingReanchor', 'Quotes hidden until they are re-anchored', m.hiddenQuotesAwaitingReanchor));
  // A phase 2 server reads long documents chapter by chapter and gates on both checks below; it says so by sending the
  // incomplete-documents figures. An older one only reports the cap hit.
  const phase2 = m.documentsIncomplete != null;
  if (m.documentsCapHit != null) {
    out.push(phase2
      ? zero('documentsCapHit', "Documents whose AI reading hit the 25-duty limit in a chapter", m.documentsCapHit, codesOf(m.documentsCapHitCodes))
      : zero('documentsCapHit', 'Documents with exactly 25 AI duties: extraction may be incomplete', m.documentsCapHit, { reportedOnly: true }));
  }
  if (m.documentsIncomplete != null) {
    const sentences = m.openDutySentences;
    out.push({
      ...zero('documentsIncomplete', 'Documents marked extraction incomplete (duty sentences with no duty or reason)', m.documentsIncomplete,
        codesOf(m.documentsIncompleteCodes)),
      ...(sentences ? { value: `${m.documentsIncomplete.toLocaleString('en-IN')} (${countOf(sentences, 'sentence', 'sentences')})` } : {}),
    });
  }
  return out;
}

/** "Met", "Not met", or, for a check not yet in the gate, "Reported only". */
export const gateCheckState = (c: GateCheck) => (c.reportedOnly ? 'Reported only' : c.met ? 'Met' : 'Not met');
