import type { AiRun, CandidatesDiff } from '../../api/admin';
import { ApiError } from '../../api/client';
import { countOf, fmtInstant } from '../../api/format';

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

/** What an editor did with a shadow run: "Promoted 28 Dec 2026", "Discarded 28 Dec 2026", or nothing. */
export function shadowFate(r: Pick<AiRun, 'promotedAt' | 'discardedAt'>): string | undefined {
  if (r.promotedAt) return `Promoted ${fmtInstant(r.promotedAt)}`;
  if (r.discardedAt) return `Discarded ${fmtInstant(r.discardedAt)}`;
  return undefined;
}

/** The job of one chapter's call when a long document is read chapter by chapter (phase 2, C1). */
export const CHAPTER_JOB = 'ai-simplify-chapter';
const isPart = (r: AiRun) => r.job === CHAPTER_JOB || r.parentRunId != null;

/** A document run with its chapter calls, in the order they ran. A run read whole has none. */
export type RunGroup = { run: AiRun; parts: AiRun[] };

/**
 * The runs as the history card lists them: each document run once, with its chapter calls under it rather than as
 * runs of their own. A chapter call whose document run isn't in the list is listed on its own.
 */
export function groupRuns(runs: AiRun[]): RunGroup[] {
  const ids = new Set(runs.filter((r) => !isPart(r)).map((r) => r.id));
  const parts = new Map<number, AiRun[]>();
  for (const r of runs) {
    if (isPart(r) && r.parentRunId != null && ids.has(r.parentRunId)) parts.set(r.parentRunId, [...(parts.get(r.parentRunId) ?? []), r]);
  }
  return runs.filter((r) => !isPart(r) || r.parentRunId == null || !ids.has(r.parentRunId))
    .map((run) => ({ run, parts: (parts.get(run.id) ?? []).sort((a, b) => a.id - b.id) }));
}

/** "Read by chapter: 3 calls", or nothing for a run read whole. */
export const readByChapterText = (g: RunGroup) => (g.parts.length ? `Read by chapter: ${countOf(g.parts.length, 'call', 'calls')}` : undefined);

/** The reading, or one of its chapter calls, reached the limit of 25 duties, so the document may have more. */
export const capHit = (g: RunGroup) => !!g.run.capHit || g.parts.some((p) => p.capHit);

export const changeCount = (d?: CandidatesDiff) => (d ? d.added.length + d.changed.length + d.removed.length : 0);

/** "2 added, 1 changed, 1 removed", leaving out the empty ones. */
export function diffCountsText(d: CandidatesDiff): string {
  const parts = [[d.added.length, 'added'], [d.changed.length, 'changed'], [d.removed.length, 'removed']] as const;
  return parts.filter(([n]) => n > 0).map(([n, what]) => `${n} ${what}`).join(', ');
}

/** A shadow run waits: the server names it, or (older answers) it differs from the register. It may differ in no duty. */
export const isWaiting = (d?: CandidatesDiff) => !!d && (d.aiRunId != null || changeCount(d) > 0);

export const promoteTitle = (d: CandidatesDiff) =>
  (changeCount(d) > 0 ? `Promote ${countOf(changeCount(d), 'change', 'changes')} to the register?` : 'Promote this shadow run?');

/** What a promote does: the server applies the whole reading, not only the duties. */
export const promoteBody = (d: CandidatesDiff) =>
  `${changeCount(d) > 0 ? `${diffCountsText(d)}. ` : 'No duty changes. '}Codes stay the same where a duty matches one in the register. `
  + "The document's summary, what changed and penalty notes are replaced by this run's too.";

/** The field keys the server compares (ShadowCandidates.Change); any other key shows as sent. */
const FIELD_LABELS: Record<string, string> = {
  title: 'Title', plain: 'Plain line', quote: 'Quote', para: 'Paragraph', address: 'Clause', due: 'Due', dutyType: 'Duty type',
};
export const fieldLabel = (key: string) => FIELD_LABELS[key] ?? key;
