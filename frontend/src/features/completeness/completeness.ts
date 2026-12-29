import type { DutySentence, DutySentencesPage, ReviewItem, ReviewProgress } from '../../api/admin';
import { isOthersDuty } from '../dutyCard/dutyCard';
import { reviewSourceTag } from '../review/review';

/** Why a duty sentence sets no duty of the entity. */
export const NO_DUTY_REASONS = [
  { code: 'explains_only', label: 'It explains, defines or gives background' },
  { code: 'not_entity_duty', label: "Someone else's duty (RBI, a customer, an auditor)" },
  { code: 'repeats_another', label: 'It repeats a duty set elsewhere' },
  { code: 'withdrawn_rule', label: 'The rule is withdrawn' },
  { code: 'other', label: 'Other (note required)' },
];

/** The scanner's answer as a list, whether the server sends `{ items }` or a bare list. */
export const sentencesOf = (d?: DutySentencesPage | DutySentence[]) => (Array.isArray(d) ? d : d?.items ?? []);

/** Open sentences whose subject is the entity: the possible missed duties. */
export const missedOf = (all: DutySentence[]) => all.filter((s) => s.disposition === 'open' && !isOthersDuty(s.bearer));
/** Sentences whose subject is RBI, a customer, an auditor or another body: never counted as missed. */
export const othersOf = (all: DutySentence[]) => all.filter((s) => isOthersDuty(s.bearer));

export type Completeness = { complete: boolean; title: string; line: string };

/**
 * The banner: "Extraction incomplete: 31 of 40 duty sentences matched" while any sentence of the entity's is open,
 * with the counts when the server sends them; else that every flagged sentence has a duty or a reason.
 */
export function completeness(page: DutySentencesPage | DutySentence[] | undefined): Completeness {
  const all = sentencesOf(page);
  const missed = missedOf(all).length;
  const counts = !Array.isArray(page) && page?.total != null && page.matched != null ? { matched: page.matched, total: page.total } : undefined;
  // The server says whether any sentence is still open; an answer without it is worked out from the list.
  const incomplete = !Array.isArray(page) && page?.incomplete != null ? page.incomplete : missed > 0;
  if (!incomplete) {
    return { complete: true, title: counts ? `Extraction complete: ${counts.matched} of ${counts.total} duty sentences matched or explained` : 'Extraction complete',
      line: 'Every sentence with duty words has a duty or a reason.' };
  }
  const title = counts
    ? `Extraction incomplete: ${counts.matched.toLocaleString('en-IN')} of ${counts.total.toLocaleString('en-IN')} duty sentences matched`
    : `Extraction incomplete: ${missed.toLocaleString('en-IN')} duty ${missed === 1 ? 'sentence has' : 'sentences have'} no duty yet`;
  return { complete: false, title, line: 'This document stays out of the weekly email until every flagged sentence has a duty or a reason.' };
}

/** The duty words in a sentence, to show in bold: shall, should, must, is required to, are advised to. */
const DUTY_WORDS = /\b(shall(?:\s+not)?|should|must|(?:is|are)\s+required\s+to|(?:is|are)\s+advised\s+to)\b/gi;

export type Piece = { text: string; duty: boolean };
export function dutyWordPieces(sentence: string): Piece[] {
  const pieces: Piece[] = [];
  let at = 0;
  for (const m of sentence.matchAll(DUTY_WORDS)) {
    if (m.index! > at) pieces.push({ text: sentence.slice(at, m.index), duty: false });
    pieces.push({ text: m[0], duty: true });
    at = m.index! + m[0].length;
  }
  if (at < sentence.length) pieces.push({ text: sentence.slice(at), duty: false });
  return pieces;
}

export type LabelCounts = { checked: number; secondCheck: number; autoChecked: number; aiDraft: number; total: number; partial: boolean };

/**
 * Lines by label for one document. From `progress` when the server sends it (done includes pending second checks);
 * AUTO_CHECKED and AI drafts are counted from the lines listed. `partial`: more lines than were listed.
 */
export function labelCounts(items: ReviewItem[], progress?: ReviewProgress): LabelCounts {
  const tags = items.map((x) => reviewSourceTag(x).kind);
  const count = (k: string) => tags.filter((t) => t === k).length;
  const secondCheck = progress?.pendingSecondCheck ?? count('SECOND_CHECK_PENDING');
  const checked = progress ? progress.done - secondCheck : count('REVIEWED');
  const autoChecked = count('AUTO_CHECKED');
  const aiDraft = progress ? Math.max(0, progress.left - autoChecked) : count('AI_UNCHECKED');
  const total = progress?.total ?? items.length;
  return { checked: Math.max(0, checked), secondCheck, autoChecked, aiDraft, total, partial: !!progress && items.length < progress.total };
}

export const BATCH_LINE = "Lines that passed every check and aren't dated, returns, prohibitions or penalty-linked. At most 10 at a time. 1 in 5 goes to a blind audit.";
export const BATCH_FOOT = 'One audit error reopens the whole batch. Batch accept turns itself off if audit errors go above 3%.';
