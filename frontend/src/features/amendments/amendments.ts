import type { AmendmentItem, AmendmentOperation, AmendmentStatus, AmendmentStatusFilter, AmendmentsPage } from '../../api/admin';
import type { Tone } from '../../components/ui';

export const STATUS_LOOK: Record<AmendmentStatus, { label: string; tone: Tone }> = {
  applied: { label: 'Applied', tone: 'green' },
  failed: { label: 'Failed', tone: 'red' },
  pending: { label: 'Pending', tone: 'amber' },
  manual: { label: 'Applied by hand', tone: 'neutral' },
};
export const statusLook = (s: string) => STATUS_LOOK[s as AmendmentStatus] ?? { label: s, tone: 'neutral' as Tone };

const FILTERS: { value: AmendmentStatusFilter; label: string }[] = [
  { value: 'failed', label: 'Failed' }, { value: 'pending', label: 'Pending' }, { value: 'applied', label: 'Applied' },
  { value: 'manual', label: 'By hand' }, { value: 'all', label: 'All' },
];

/** The filter's options, each with its count when the server sent counts: "Failed (2)". */
export function filterOptions(counts?: AmendmentsPage['counts']) {
  const total = counts ? Object.values(counts).reduce((a, b) => a + (b ?? 0), 0) : undefined;
  return FILTERS.map((f) => {
    const n = f.value === 'all' ? total : counts?.[f.value];
    return { value: f.value, label: n == null ? f.label : `${f.label} (${n.toLocaleString('en-IN')})` };
  });
}

const q = (s?: string | null) => `'${(s ?? '').trim()}'`;
/** "In para 5.2" or "In para 5.2, clause (b)". */
const where = (op: AmendmentOperation) => `In para ${op.target ?? '?'}${op.part ? `, ${op.part}` : ''}`;
const partOf = (op: AmendmentOperation) => (op.part ? `the ${op.part} of para ${op.target ?? '?'}` : `para ${op.target ?? '?'}`);

/**
 * An operation in plain words, as the server's `words` say it: "In para 5.2, replace 'fifteen days' with 'seven
 * days'." Used when an older answer sends only the operation.
 */
export function operationWords(op?: AmendmentOperation | null): string {
  if (!op) return 'The operation was not sent.';
  switch (op.kind) {
    case 'substitute_words': return `${where(op)}, replace ${q(op.oldWords)} with ${q(op.newWords)}.`;
    case 'insert_words': return `${where(op)}, insert ${q(op.newWords)} ${op.before ? 'before' : 'after'} ${q(op.oldWords)}.`;
    case 'delete_words': return `${where(op)}: delete ${q(op.oldWords)}.`;
    case 'substitute_part': return `Replace ${partOf(op)} with new text.`;
    case 'insert_paragraph': return `Insert para ${op.newNo ?? '?'} after para ${op.target ?? '?'}.`;
    case 'insert_part': return `In para ${op.target ?? '?'}: insert new text${op.part ? ` after ${op.part}` : ' at its end'}.`;
    case 'delete_part': return op.part ? `In para ${op.target ?? '?'}: delete the ${op.part}.` : `Delete para ${op.target ?? '?'}.`;
    case 'unread': return `Couldn't read: ${op.sentence ?? 'the sentence'}`;
    default: return op.sentence ? `Couldn't read: ${op.sentence}` : 'An operation this page does not know.';
  }
}

export const itemWords = (i: AmendmentItem) => i.words ?? operationWords(i.operation);

/** Only failed and pending operations can be marked as applied by hand; applied and manual ones can't be retried. */
export const canMarkManual = (i: Pick<AmendmentItem, 'status'>) => i.status === 'failed' || i.status === 'pending';
export const canRetry = (items: Pick<AmendmentItem, 'status'>[]) => items.some(canMarkManual);

export type AmendmentGroup = { code: string; title?: string; parentCode?: string; parentTitle?: string; effectiveOn?: string; items: AmendmentItem[] };

/** Items grouped by amendment, keeping the server's order (newest amendment first, then each operation's index). */
export function groupByAmendment(items: AmendmentItem[]): AmendmentGroup[] {
  const groups = new Map<string, AmendmentGroup>();
  for (const i of items) {
    const key = `${i.amendmentCode}→${i.parentCode ?? ''}`;
    let g = groups.get(key);
    if (!g) {
      g = { code: i.amendmentCode, title: i.amendmentTitle, parentCode: i.parentCode, parentTitle: i.parentTitle, effectiveOn: i.effectiveOn, items: [] };
      groups.set(key, g);
    }
    g.items.push(i);
  }
  return [...groups.values()];
}

export const NOTE_MAX = 1000;
