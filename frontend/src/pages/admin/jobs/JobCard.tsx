import type { Job } from '../../../api/admin';
import { fmtDateTime, fmtFromNow, fmtTime } from '../../../api/format';
import { Badge, Card } from '../../../components/ui';
import { jobCardId } from '../../../features/howItWorks/howItWorks';
import { RunNowButton } from './RunNowButton';
import { RunRow } from './RunRow';
import { lastFinished, lastRunFailed, runDuration, triggerText } from './jobText';
import { runErrorText, useRunJob } from './useRunJob';

/** One scheduled job: what it does, when it runs, its recent runs and a Run now button. */
export function JobCard({ job }: { job: Job }) {
  const start = useRunJob(job);
  const error = runErrorText(start.error);
  const runs = job.currentRun ? [job.currentRun, ...job.runs] : job.runs;
  return (
    <Card id={jobCardId(job.id)} title={job.name} actions={<RunNowButton job={job} pending={start.isPending} onRun={() => start.mutate()} />}>
      <p className="muted small">{job.description}</p>
      <JobBadges job={job} />
      {!job.available && <p className="small">Can't run on this server. {job.unavailableReason}</p>}
      {error && <div className="banner" role="alert">{error}</div>}
      <JobFacts job={job} />
      <h3 className="sub">Recent runs</h3>
      {runs.length === 0
        ? <p className="muted small">No runs since the server started.</p>
        : <ul className="rows compact">{runs.map((r) => <RunRow key={`${r.trigger}-${r.startedAt}`} run={r} />)}</ul>}
    </Card>
  );
}

function JobBadges({ job }: { job: Job }) {
  return (
    <div className="badges">
      <Badge>{job.scheduled ? job.scheduleText : 'Schedule off'}</Badge>
      {job.running && <Badge tone="blue">Running</Badge>}
      {lastRunFailed(job) && <Badge tone="red">Last run failed</Badge>}
      {!job.available && <Badge tone="amber">Can't run here</Badge>}
      {job.costsCredits && <Badge tone="amber">Costs API credits</Badge>}
    </div>
  );
}

function JobFacts({ job }: { job: Job }) {
  const last = lastFinished(job);
  const current = job.running ? job.currentRun : undefined;
  return (
    <dl className="facts">
      {current && <>
        <dt>Running since</dt>
        <dd><time dateTime={current.startedAt}>{fmtTime(current.startedAt)}</time> · {triggerText(current)}</dd>
      </>}
      <dt>Last run</dt>
      <dd>{last
        ? <><time dateTime={last.startedAt}>{fmtDateTime(last.startedAt)}</time> · took {runDuration(last)}</>
        : 'Not run since the server started'}</dd>
      <dt>Next run</dt>
      <dd>{job.nextRunAt
        ? <><time dateTime={job.nextRunAt}>{fmtDateTime(job.nextRunAt)}</time> ({fmtFromNow(job.nextRunAt)})</>
        : 'Only when you press Run now'}</dd>
    </dl>
  );
}
