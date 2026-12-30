import { useParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { ApiError, api } from '../api/client';
import { fmtInstant } from '../api/format';
import { Card, EmptyState, ErrorState, Loading, PageHeader } from '../components/ui';
import { progressLabel, progressSteps, reportTypeLabel } from '../features/reports/report';
import { usePageTitle } from '../hooks/usePageTitle';

/**
 * A reader's report, by the tracking link they got after sending it: what they said looked wrong, and where it is
 * (Received, Being checked, Fixed, No change) with the editor's note. It never shows the reader's contact.
 */
export function ReportStatusPage() {
  const { token = '' } = useParams();
  usePageTitle('Your report');
  const q = useQuery({ queryKey: ['report-status', token], queryFn: () => api.reportStatus(token), retry: false });
  if (q.isLoading) return <Loading label="Loading your report" />;
  if (q.error instanceof ApiError && q.error.status === 404) {
    return <EmptyState icon="flag" title="We can't find this report">Check that the link is complete. Reports are kept while editors work on them.</EmptyState>;
  }
  if (q.error) return <ErrorState error={q.error} />;
  const r = q.data!;
  return (
    <div className="stack report-status">
      <PageHeader title="Your report" subtitle={r.obligationTitle ? `About: ${r.obligationTitle}${r.documentTitle ? ` · ${r.documentTitle}` : ''}` : undefined} />
      <Card title={`Status: ${r.statusLabel ?? progressLabel(r.status)}`}>
        <ol className="progress-steps" aria-label="Where your report is">
          {progressSteps(r.status).map((p) => (
            <li key={p.key} className={p.done ? 'is-done' : undefined} aria-current={p.current ? 'step' : undefined}>
              <span className="progress-label">{p.label}</span>
              {p.line && <span className="small muted">{p.line}</span>}
            </li>
          ))}
        </ol>
        {r.statusNote && <p><strong>Editor's note:</strong> {r.statusNote}</p>}
        <dl className="facts">
          <dt>What you said looks wrong</dt><dd>{r.typeLabel ?? reportTypeLabel(r.type)}</dd>
          {r.createdAt && <><dt>Sent</dt><dd>{fmtInstant(r.createdAt)}</dd></>}
          {r.statusChangedAt && <><dt>Last change</dt><dd>{fmtInstant(r.statusChangedAt)}</dd></>}
          {r.closedAt && <><dt>Closed</dt><dd>{fmtInstant(r.closedAt)}</dd></>}
        </dl>
        <p className="small muted">This page never shows your email. If you gave one, it is deleted 90 days after the report is closed.</p>
      </Card>
    </div>
  );
}
