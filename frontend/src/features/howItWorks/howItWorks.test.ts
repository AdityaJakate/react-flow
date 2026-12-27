import { expect, it } from 'vitest';
import { isAiStep, isTimed, outcomeBadge, stepKind } from './howItWorks';

it('says who or what does each step, from the kind the server sends', () => {
  expect(stepKind({ kind: 'job', scheduled: true }).label).toBe('Runs by itself');
  expect(stepKind({ kind: 'timer', scheduled: true }).label).toBe('Runs by itself');
  expect(stepKind({ kind: 'job', scheduled: false }).label).toBe('Runs when you press Run now');
  expect(stepKind({ kind: 'timer', scheduled: false }).label).toBe('Schedule off');
  expect(stepKind({ kind: 'person', scheduled: false })).toEqual({ label: 'A person does this', person: true });
  expect(stepKind({ kind: 'readers', scheduled: false })).toEqual({ label: 'Readers do this', person: true });
});

it('reads the kind, not the id: an id that sounds like a person does not make a job one', () => {
  expect(stepKind({ kind: 'job', scheduled: true, id: 'reader-reports' } as Parameters<typeof stepKind>[0]).person).toBe(false);
  expect(stepKind({ kind: 'person', scheduled: false, id: 'split' } as Parameters<typeof stepKind>[0]).label).toBe('A person does this');
  expect((['job', 'timer', 'person', 'readers'] as const).map((kind) => isTimed({ kind }))).toEqual([true, true, false, false]);
});

it('marks only the AI steps as AI', () => {
  expect(['ai-simplify', 'ai-duty-pass', 'rbi-import', 'editor-review', 'mail'].map((id) => isAiStep({ id }))).toEqual([true, true, false, false, false]);
});

it('words how the last run went', () => {
  const run = { trigger: 'SCHEDULE' as const, startedAt: '2026-12-27T06:30:00Z' };
  expect(outcomeBadge({ kind: 'job' })).toEqual({ tone: 'neutral', text: 'Not run since the server started' });
  expect(outcomeBadge({ kind: 'job', lastRun: run })).toEqual({ tone: 'blue', text: 'Running' });
  expect(outcomeBadge({ kind: 'job', lastRun: { ...run, finishedAt: '2026-12-27T06:31:00Z', outcome: 'FAILED' } })).toEqual({ tone: 'red', text: 'Last run failed' });
  expect(outcomeBadge({ kind: 'person' })).toBeUndefined();
  expect(outcomeBadge({ kind: 'timer' })).toEqual({ tone: 'neutral', text: 'Not run since the server started' });
  expect(outcomeBadge({ kind: 'readers', lastRun: { ...run, finishedAt: run.startedAt, outcome: 'SKIPPED' } })).toEqual({ tone: 'neutral', text: 'Last run skipped' });
});
