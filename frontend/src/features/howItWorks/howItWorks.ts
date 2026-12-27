import type { FlowStep, RunOutcome } from '../../api/admin';
import type { Tone } from '../../components/ui';

export type KindBadge = { label: string; person: boolean };

/** A step with a timer: a scheduled job, or a step with its own schedule such as a morning backfill or the weekly email. */
export const isTimed = (step: Pick<FlowStep, 'kind'>) => step.kind === 'job' || step.kind === 'timer';

/** Who or what does a step, as the server names it. Timed steps also say whether they run by themselves. */
export function stepKind(step: Pick<FlowStep, 'kind' | 'scheduled'>): KindBadge {
  switch (step.kind) {
    case 'job': return { label: step.scheduled ? 'Runs by itself' : 'Runs when you press Run now', person: false };
    case 'timer': return { label: step.scheduled ? 'Runs by itself' : 'Schedule off', person: false };
    case 'person': return { label: 'A person does this', person: true };
    case 'readers': return { label: 'Readers do this', person: true };
  }
}

/** The AI steps, which take the teal number: teal means AI and nothing else. The server doesn't mark them, so the id does. */
export const isAiStep = (step: Pick<FlowStep, 'id'>) => /(^|[-_])ai([-_]|$)/i.test(step.id);

const OUTCOME_BADGE: Record<RunOutcome, { tone: Tone; text: string }> = {
  SUCCEEDED: { tone: 'green', text: 'Last run worked' },
  FAILED: { tone: 'red', text: 'Last run failed' },
  SKIPPED: { tone: 'neutral', text: 'Last run skipped' },
};

/** How the step's last run went, in words. A step with no timer and no run has none. */
export function outcomeBadge(step: Pick<FlowStep, 'kind' | 'lastRun'>): { tone: Tone; text: string } | undefined {
  const run = step.lastRun;
  if (!run) return isTimed(step) ? { tone: 'neutral', text: 'Not run since the server started' } : undefined;
  if (!run.finishedAt || !run.outcome) return { tone: 'blue', text: 'Running' };
  return OUTCOME_BADGE[run.outcome];
}

export const RUN_WORDS: Record<RunOutcome, string> = { SUCCEEDED: 'Worked', FAILED: 'Failed', SKIPPED: 'Skipped' };

/** The Scheduled jobs card of a job, which the Jobs page scrolls to and focuses. */
export const jobCardId = (jobId: string) => `job-${jobId}`;
