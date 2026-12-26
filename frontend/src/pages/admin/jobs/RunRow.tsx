import type { JobRun } from '../../../api/admin';
import { fmtDateTime } from '../../../api/format';
import { Badge } from '../../../components/ui';
import { OUTCOME, runDuration, runText, triggerText } from './jobText';

/** One line of a job's recent runs: outcome, what it did, and when, how and how long. */
export function RunRow({ run }: { run: JobRun }) {
  const outcome = run.outcome ? OUTCOME[run.outcome] : { label: 'Running', tone: 'blue' as const };
  const text = runText(run);
  const duration = runDuration(run);
  return (
    <li className="row">
      <div className="row-main">
        <div><Badge tone={outcome.tone}>{outcome.label}</Badge>{text && <> {text}</>}</div>
        <div className="row-meta">
          <time dateTime={run.startedAt}>{fmtDateTime(run.startedAt, { year: false })}</time>
          <span aria-hidden>·</span><span>{triggerText(run)}</span>
          {duration && <><span aria-hidden>·</span><span>{duration}</span></>}
        </div>
      </div>
    </li>
  );
}
