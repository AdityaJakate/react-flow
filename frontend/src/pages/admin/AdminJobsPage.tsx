import { Card, EmptyState, ErrorState, LiveRegion, Loading } from '../../components/ui';
import { useScrollToHash } from '../../hooks/useScrollToHash';
import { JobCard } from './jobs/JobCard';
import { useJobs } from './jobs/useJobs';
import { useRunAnnouncements } from './jobs/useRunAnnouncements';

/** The server's scheduled jobs, with their recent runs and a way to run each by hand. */
export function AdminJobsPage() {
  const q = useJobs();
  const announcement = useRunAnnouncements(q.data?.jobs);
  // A link such as How it works' "Open in Scheduled jobs" names a job's card in the hash.
  useScrollToHash(!!q.data);
  if (q.isLoading) return <Loading label="Loading jobs" />;
  // A failed poll keeps what the page last read; only a page with nothing to show gives way to the error.
  if (!q.data) return <ErrorState error={q.error} />;
  const { scheduledRunsOn, jobs } = q.data;
  return (
    <div className="stack">
      {q.error && <div className="banner" role="status">Couldn't refresh this page. It shows what it last read.</div>}
      {jobs.length === 0 ? <Card><EmptyState icon="calendar" title="No scheduled jobs on this server." /></Card> : <>
        {!scheduledRunsOn && (
          <div className="callout">
            <strong className="callout-title">Schedules are off</strong>
            Nothing runs by itself on this server, so it won't call RBI's site or spend AI credits. You can still run any job by hand.
          </div>
        )}
        {jobs.map((j) => <JobCard key={j.id} job={j} />)}
        <p className="muted small">The server keeps the last 10 runs of each job and starts a fresh list when it restarts. Times are in your local time.</p>
      </>}
      <LiveRegion announcement={announcement} />
    </div>
  );
}
