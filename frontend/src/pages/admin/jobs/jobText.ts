import type { Job, JobRun, RunOutcome, RunTrigger } from '../../../api/admin';
import { fmtDuration } from '../../../api/format';
import type { Tone } from '../../../components/ui';

export const OUTCOME: Record<RunOutcome, { label: string; tone: Tone }> = {
  SUCCEEDED: { label: 'Succeeded', tone: 'green' },
  FAILED: { label: 'Failed', tone: 'red' },
  SKIPPED: { label: 'Skipped', tone: 'neutral' },
};

export const TRIGGER_TEXT: Record<RunTrigger, (run: JobRun) => string> = {
  SCHEDULE: () => 'On schedule',
  MANUAL: (run) => (run.triggeredBy ? `By ${run.triggeredBy}` : 'By hand'),
  STARTUP: () => 'When the server started',
};

export const triggerText = (run: JobRun) => TRIGGER_TEXT[run.trigger](run);

/** Why a run failed. An empty error or summary counts as none. */
export const failureReason = (run: JobRun) => run.error || run.summary || 'no reason given';

/** What a run did, in one line. A run still going has nothing to say yet. */
export function runText(run: JobRun): string {
  if (run.outcome === 'FAILED') return `Failed: ${failureReason(run)}`;
  if (run.outcome === 'SKIPPED') return run.summary || 'Skipped because a run was already going.';
  return run.summary ?? '';
}

/** How long a finished run took, or undefined while it runs. */
export const runDuration = (run: JobRun) =>
  run.finishedAt ? fmtDuration(new Date(run.finishedAt).getTime() - new Date(run.startedAt).getTime()) : undefined;

/** The newest run that has finished. */
export const lastFinished = (job: Job) => job.runs.find((r) => r.finishedAt);

export const lastRunFailed = (job: Job) => lastFinished(job)?.outcome === 'FAILED';

/** The second step before anything that spends AI credits, shared by every button that starts one. */
export const SPEND_CREDITS = {
  confirmLabel: 'Run and spend credits',
  warning: 'Each document it simplifies costs API credits.',
} as const;
