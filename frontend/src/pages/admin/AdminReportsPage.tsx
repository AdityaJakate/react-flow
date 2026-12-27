import { useMemo } from 'react';
import { Link } from 'react-router-dom';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { adminApi, type ReportView, type ReportsPage } from '../../api/admin';
import { fmtDateTime, fmtFromNow } from '../../api/format';
import {
  Badge, Button, Card, DataTable, EmptyState, ErrorState, LinkButton, Loading, Segmented, ServerPager, type Column, type IconName,
} from '../../components/ui';
import { reportKeys } from '../../features/reports/reportKeys';
import { LONG_MESSAGE, isReportsView, reportViewOptions, reportsCountText, reviewLink, type ReportsView } from '../../features/reports/reportsAdmin';
import { useReportChange } from '../../features/reports/useReports';
import { usePageTitle } from '../../hooks/usePageTitle';
import { useClampPage } from '../../hooks/useClampPage';
import { useUrlState } from '../../hooks/useUrlState';

const PAGE_SIZE = 50;
const NO_COUNTS: ReportsPage['counts'] = { new: 0, done: 0 };

const EMPTY: Record<ReportsView, { icon: IconName; title: string; body?: string }> = {
  new: { icon: 'check', title: 'No new reports.', body: 'When a reader presses Report an error on a duty, it shows here.' },
  done: { icon: 'flag', title: 'No reports are done yet.' },
  all: { icon: 'flag', title: 'No reader has reported an error yet.' },
};

const actionId = (r: ReportView) => `report-action-${r.id}`;
const SWITCH_ID = 'reports-switch';

/** What readers sent with Report an error, newest first, with Mark done and Reopen. */
export function AdminReportsPage() {
  usePageTitle('Reports');
  const { get, set } = useUrlState();
  const status = get('status');
  const view: ReportsView = isReportsView(status) ? status : 'new';
  const page = Number(get('page') ?? 0) || 0;
  const q = useQuery({
    queryKey: [...reportKeys.list, { view, page }],
    queryFn: () => adminApi.reports({ status: view, page, size: PAGE_SIZE }),
    placeholderData: keepPreviousData,
  });
  const items = q.data?.items ?? NONE;
  const counts = q.data?.counts ?? NO_COUNTS;
  const setPage = (p: number) => set({ page: p ? String(p) : undefined });
  useClampPage({ loaded: q.isSuccess && !q.isPlaceholderData, empty: items.length === 0, page, total: q.data?.total ?? 0, size: PAGE_SIZE, onPage: setPage });

  // In All the row stays, now Done or New, so the keyboard stays on it. In New or Done the row leaves: the keyboard
  // goes on to the next row's first action, else back to the switch.
  const change = useReportChange((r) => {
    const next = view === 'all' ? r : items[items.findIndex((x) => x.id === r.id) + 1] ?? items.find((x) => x.id !== r.id);
    const target = next ? `#${actionId(next)} button` : `#${SWITCH_ID} [aria-checked="true"]`;
    setTimeout(() => document.querySelector<HTMLElement>(target)?.focus(), 0);
  });
  const saving = change.isPending ? change.variables?.id : undefined;
  const { mutate } = change;
  const columns = useMemo(() => reportColumns(view, mutate, saving), [view, mutate, saving]);

  return (
    <div className="stack">
      <div className="review-filters">
        <div id={SWITCH_ID}>
          <Segmented label="Reports to show" options={reportViewOptions(counts)} value={view}
                     onChange={(v) => set({ status: v === 'new' ? undefined : v, page: undefined })} />
        </div>
        <p className="small count-line" aria-live="polite">{q.data ? reportsCountText(view, counts) : ''}</p>
      </div>
      {q.isLoading ? <Loading label="Loading reports" /> : q.error ? <ErrorState error={q.error} /> : (
        <Card padded={false}>
          {items.length === 0 ? <EmptyState {...EMPTY[view]}>{EMPTY[view].body}</EmptyState> : <>
            <DataTable rows={items} columns={columns} rowKey={(r) => String(r.id)} pageSize={PAGE_SIZE} caption="Reports from readers"
                       searchText={(r) => `${r.obligationTitle ?? ''} ${r.documentTitle ?? ''} ${r.message} ${r.contact ?? ''}`}
                       searchPlaceholder="Search this page" emptyText="No reports on this page match." />
            <ServerPager page={page} total={q.data!.total} size={PAGE_SIZE} onPage={setPage} />
          </>}
        </Card>
      )}
      <p className="muted small">
        Readers send these from the Report an error button on a duty. Mark a report done once you have checked it and fixed the
        duty if needed. Done reports stay here, under Done.
      </p>
    </div>
  );
}

const NONE: ReportView[] = [];

/** `saving`: the report being changed now, whose buttons wait. */
function reportColumns(view: ReportsView, onChange: (r: ReportView) => void, saving?: number): Column<ReportView>[] {
  const columns: Column<ReportView>[] = [
    { key: 'duty', header: 'Duty', narrow: 'title', render: (r) => <DutyCell report={r} /> },
    { key: 'message', header: 'Message', narrow: 'full', render: (r) => <MessageCell message={r.message} /> },
    { key: 'from', header: 'From', render: (r) => r.contact || <span className="muted">Not given</span> },
    { key: 'sent', header: 'Sent', width: '130px', sortValue: (r) => r.createdAt,
      render: (r) => <time dateTime={r.createdAt} title={fmtDateTime(r.createdAt)}>{fmtFromNow(r.createdAt)}</time> },
  ];
  if (view === 'all') {
    columns.push({ key: 'status', header: 'Status', width: '90px',
      render: (r) => (r.status === 'new' ? <Badge tone="amber">New</Badge> : <Badge tone="green">Done</Badge>) });
  }
  columns.push({ key: 'actions', header: 'Actions', hideHeader: true, render: (r) => <ReportActions report={r} onChange={onChange} busy={r.id === saving} /> });
  return columns;
}

/** A gone duty has no title any more and nothing to open. */
const dutyTitle = (r: ReportView) => r.obligationTitle ?? undefined;

function DutyCell({ report: r }: { report: ReportView }) {
  const title = dutyTitle(r);
  return (
    <>
      {title ? <Link to={reviewLink(r)} className="cell-title">{title}</Link> : <span className="cell-title">Duty no longer exists</span>}
      {r.documentTitle && <span className="cell-sub">{r.documentTitle}</span>}
    </>
  );
}

function MessageCell({ message }: { message: string }) {
  if (message.length <= LONG_MESSAGE) return <span className="clamp-2">{message}</span>;
  return (
    <div className="report-message-cell">
      <span className="clamp-2">{message}</span>
      <details>
        <summary className="text-btn small">Read all</summary>
        <p>{message}</p>
      </details>
    </div>
  );
}

function ReportActions({ report: r, onChange, busy }: { report: ReportView; onChange: (r: ReportView) => void; busy: boolean }) {
  const title = dutyTitle(r) ?? 'a duty that no longer exists';
  return (
    <div className="cell-actions" id={actionId(r)}>
      {r.status === 'new'
        ? <Button size="sm" icon="check" aria-label={`Mark done: ${title}`} disabled={busy} onClick={() => onChange(r)}>Mark done</Button>
        : <Button size="sm" variant="ghost" icon="refresh" aria-label={`Reopen: ${title}`} disabled={busy} onClick={() => onChange(r)}>Reopen</Button>}
      {dutyTitle(r) && <LinkButton size="sm" variant="ghost" to={reviewLink(r)} aria-label={`Open in review: ${title}`}>Open in review</LinkButton>}
    </div>
  );
}
