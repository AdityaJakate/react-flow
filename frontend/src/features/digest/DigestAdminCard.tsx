import { useQuery } from '@tanstack/react-query';
import { adminApi, type DigestAdmin } from '../../api/admin';
import { fmtInstant } from '../../api/format';
import { GateLine } from '../../components/GateLine';
import { Card, ErrorState, Loading } from '../../components/ui';

/** "Waiting to confirm 4 · On 31 · Stopped 2". */
export const countsText = ({ pending, active, unsubscribed }: DigestAdmin['counts']) =>
  `Waiting to confirm ${pending} · On ${active} · Stopped ${unsubscribed}`;

/** "Last run 22 Dec 2026: sent 12, skipped 19 (nothing new)", with failures when there were any. */
export function lastRunText(run: NonNullable<DigestAdmin['lastRun']>): string {
  const parts = [`sent ${run.sent}`, `skipped ${run.nothingNew} (nothing new)`];
  if (run.failed > 0) parts.push(`failed ${run.failed}`);
  return `Last run ${fmtInstant(run.ranAt)}: ${parts.join(', ')}`;
}

/** The admin's view of the weekly email: who is signed up, the last run, and why it held back. */
export function DigestAdminCard() {
  const q = useQuery({ queryKey: ['admin-digest'], queryFn: adminApi.digest });
  return (
    <Card title="Weekly email">
      {q.isLoading ? <Loading /> : q.error ? <ErrorState error={q.error} /> : <DigestStatus d={q.data!} />}
    </Card>
  );
}

function DigestStatus({ d }: { d: DigestAdmin }) {
  const run = d.lastRun;
  return (
    <div className="stack">
      {!d.available && <p className="banner small">Not set up here. Missing: {d.missing.join(', ')}.</p>}
      <p>{countsText(d.counts)}</p>
      {run ? <p>{lastRunText(run)}</p> : <p className="muted">No run since the server started.</p>}
      {run && run.outcome !== 'sent' && run.reason && <p className="banner small">Not sent: {run.reason}</p>}
      <GateLine gate={d.gate} />
      <p className="small muted">Schedule: {d.cron} ({d.zone})</p>
    </div>
  );
}
