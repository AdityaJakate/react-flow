import type { AiRun, CandidatesDiff } from '../../api/admin';
import { ApiError } from '../../api/client';
import { countOf } from '../../api/format';

export const aiRunKeys = {
  runs: (code: string) => ['admin-ai-runs', code] as const,
  candidates: (code: string) => ['admin-candidates', code] as const,
};

/** A server from before AI runs were kept answers 404. */
export const notOnThisServer = (e: unknown) => e instanceof ApiError && e.status === 404;

/** "openai · gpt-4o", or whichever part is known. */
export const modelText = (r: Pick<AiRun, 'provider' | 'model'>) => [r.provider, r.model].filter(Boolean).join(' · ') || '—';

/** "12 of 14", "12", or "—". */
export function keptText(r: Pick<AiRun, 'dutiesKept' | 'dutiesReturned'>): string {
  if (r.dutiesKept == null) return '—';
  return r.dutiesReturned != null ? `${r.dutiesKept} of ${r.dutiesReturned}` : String(r.dutiesKept);
}

/** How many duties a run dropped: the reasons' counts added up, else returned less kept. */
export function droppedCount(r: Pick<AiRun, 'dutiesDroppedReasons' | 'dutiesKept' | 'dutiesReturned'>): number | undefined {
  const reasons = r.dutiesDroppedReasons;
  if (reasons && Object.keys(reasons).length) return Object.values(reasons).reduce((a, b) => a + b, 0);
  if (r.dutiesReturned != null && r.dutiesKept != null) return Math.max(0, r.dutiesReturned - r.dutiesKept);
  return undefined;
}

/** "2 ambiguous citation, 1 no quote", most first. */
export function droppedReasonsText(r: Pick<AiRun, 'dutiesDroppedReasons'>): string {
  return Object.entries(r.dutiesDroppedReasons ?? {}).filter(([, n]) => n > 0).sort((a, b) => b[1] - a[1])
    .map(([why, n]) => `${n} ${why}`).join(', ');
}

export const changeCount = (d?: CandidatesDiff) => (d ? d.added.length + d.changed.length + d.removed.length : 0);

/** "2 added, 1 changed, 1 removed", leaving out the empty ones. */
export function diffCountsText(d: CandidatesDiff): string {
  const parts = [[d.added.length, 'added'], [d.changed.length, 'changed'], [d.removed.length, 'removed']] as const;
  return parts.filter(([n]) => n > 0).map(([n, what]) => `${n} ${what}`).join(', ');
}

export const promoteTitle = (d: CandidatesDiff) => `Promote ${countOf(changeCount(d), 'change', 'changes')} to the register?`;

const FIELD_LABELS: Record<string, string> = {
  title: 'Title', plain: 'Plain line', quote: 'Quote', para: 'Paragraph', address: 'Clause', due: 'Due', dutyType: 'Duty type',
  functions: 'Who', applicability: 'Who it covers', steps: 'Steps',
};
export const fieldLabel = (key: string) => FIELD_LABELS[key] ?? key;
