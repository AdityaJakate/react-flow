import type { Job } from '../../../api/admin';
import { ConfirmButton } from '../../../components/ui';
import { SPEND_CREDITS } from './jobText';

/** Starts a job. A job that costs API credits asks once more, next to the button, so a stray press costs nothing. */
export function RunNowButton({ job, pending, onRun }: { job: Job; pending: boolean; onRun: () => void }) {
  return (
    <ConfirmButton ask={job.costsCredits} blocked={job.running || pending || !job.available} onConfirm={onRun}
                   {...SPEND_CREDITS} icon={job.costsCredits ? 'sparkle' : 'refresh'}
                   aria-label={job.running ? `${job.name} is running` : `Run ${job.name} now`}>
      {job.running ? 'Running' : 'Run now'}
    </ConfirmButton>
  );
}
