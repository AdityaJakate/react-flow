import { fmtDate } from '../../api/format';
import { MATCH_LOOK } from '../../components/AppliesBadge';
import type { CompareRow, DocumentSummary, ImpactApplies, ImpactObligation, ProfileAnswer, TextChangeRow } from '../../api/types';

export const DRAFT_LABEL = 'Draft, not a compliance determination';

/** The three answers to "Does it apply to you?". Never a bare "No": the answers behind it are always shown. */
export const APPLIES_CHOICES: { value: ImpactApplies; label: string }[] = [
  { value: 'yes', label: 'Yes' },
  { value: 'partly', label: 'Partly' },
  { value: 'no', label: MATCH_LOOK.not_matched.label },
];

/** Impact notes are made for these types; other documents still get one, but parts may be empty. */
const NOTE_TYPES = new Set(['Notification', 'Amendment']);
export const isNoteType = (type: string) => NOTE_TYPES.has(type);

/** "RBI/2026-27/330, issued 22 Dec 2026", or "Issued 22 Dec 2026" without a reference. */
export function referenceLine(doc: Pick<DocumentSummary, 'refNo' | 'issuedOn'>): string {
  const issued = `issued ${fmtDate(doc.issuedOn)}`;
  return doc.refNo ? `${doc.refNo}, ${issued}` : issued.charAt(0).toUpperCase() + issued.slice(1);
}

/** "paragraph 3" or "paragraphs 3, 5, 7(2)"; empty when none are known. */
export function paragraphsText(paras: string[]): string {
  if (paras.length === 0) return '';
  return `${paras.length === 1 && !/,| to | and /.test(paras[0]) ? 'paragraph' : 'paragraphs'} ${paras.join(', ')}`;
}

/** "Based on your answers: NBFC, Middle Layer." An unanswered question says so. */
export function answersText(answers: ProfileAnswer[]): string {
  if (answers.length === 0) return '';
  return `Based on your answers: ${answers.map((a) => a.answer ?? `${a.question} not answered`).join(', ')}.`;
}

/** What to read when a side of a compared row isn't stored here. */
export const missingTextLine = (row: Pick<CompareRow, 'para'>) => `Not stored here. Read paragraph ${row.para} on RBI's page.`;

export const UNATTRIBUTED_NOTE = 'May come from another amendment.';

/** A row with the note that it may come from another document, when it can't be tied to this one. */
export const withAttribution = (row: TextChangeRow): CompareRow =>
  row.attributed ? row : { ...row, note: [row.note, UNATTRIBUTED_NOTE].filter(Boolean).join(' ') };

/** AI read it from the text, checked since or not. A duty a person wrote is tagged REVIEWED too, so the source decides. */
const isAiWritten = (o: ImpactObligation) => o.obligation.source === 'ai' || o.obligation.sourceTag.kind === 'AI_UNCHECKED';

/** "AI wrote these. 4 of 34 checked by an editor so far.", or with a count when people wrote some. Empty when none is AI. */
export function aiCheckedLine(all: ImpactObligation[]): string {
  const ai = all.filter(isAiWritten);
  if (ai.length === 0) return '';
  const checked = ai.filter((o) => o.obligation.sourceTag.kind === 'REVIEWED').length;
  const who = ai.length === all.length ? 'AI wrote these.' : `AI wrote ${ai.length} of these.`;
  return `${who} ${checked} of ${ai.length} checked by an editor so far.`;
}

/** "1 added", "34 added". */
export const countLabel = (n: number, kind: string) => `${n} ${kind}`;
