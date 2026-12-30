import { fmtDate } from '../../api/format';
import type { Successor, SuccessorKind } from '../../api/types';

export const UNKNOWN_LINE = "Where it went isn't known yet";

/** The words before the successor's code: "Carried into", "Changed in". */
export const LEAD: Record<string, string> = { carried_into: 'Carried into', changed_in: 'Changed in' };

/** The kinds an editor can pick, in order, with what each means. */
export const SUCCESSOR_KINDS: { value: SuccessorKind; label: string; help: string; needsCode: boolean }[] = [
  { value: 'carried_into', label: 'Carried into', help: 'The same RBI words are in a live duty of the new document.', needsCode: true },
  { value: 'changed_in', label: 'Changed in', help: 'A live duty of the new document says it with changes.', needsCode: true },
  { value: 'dropped_by_rbi', label: 'Dropped by RBI', help: 'RBI dropped it; nothing replaces it.', needsCode: false },
  { value: 'unknown', label: "Not known yet", help: 'Leave it for later.', needsCode: false },
];

export const needsCode = (kind?: string) => kind === 'carried_into' || kind === 'changed_in';

/** "Dropped by RBI on 1 Jun 2026", "Dropped by RBI" without a date. */
export const droppedText = (on?: string) => (on ? `Dropped by RBI on ${fmtDate(on)}` : 'Dropped by RBI');

/** The successor in one line of plain words, for places that can't hold a link (and for tests). */
export function successorText(s?: Successor | null): string | undefined {
  if (!s) return undefined;
  if (needsCode(s.kind) && s.code) return `${LEAD[s.kind]} ${s.code}${s.title ? ` (${s.title})` : ''}`;
  if (s.kind === 'dropped_by_rbi') return droppedText(s.on);
  if (s.kind === 'unknown') return UNKNOWN_LINE;
  return s.line ?? UNKNOWN_LINE;
}

/** Where the successor duty's card is: its document's Obligations tab. */
export const successorPath = (s: Pick<Successor, 'code' | 'documentCode'>) =>
  (s.code && s.documentCode ? `/documents/${encodeURIComponent(s.documentCode)}?tab=obligations#ob-${encodeURIComponent(s.code)}` : undefined);

export const CAUSE_TEXT: Record<string, string> = {
  document_ended: 'Its document ended',
  paragraph_deleted: 'An amendment deleted its paragraph',
};
