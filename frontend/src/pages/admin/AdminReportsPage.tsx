import { useCallback, useMemo } from 'react';
import { Link } from 'react-router-dom';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { adminApi, type ReportState, type ReportView, type ReportsPage } from '../../api/admin';
import { fmtDateTime, fmtFromNow } from '../../api/format';
import {
  Card, DataTable, EmptyState, ErrorState, LinkButton, Loading, Segmented, ServerPager, type Column, type IconName,
} from '../../components/ui';
import { ContactCell, ReportStatusBadge, ReportStatusControl } from '../../features/reports/ReportControls';
import { reportKeys } from '../../features/reports/reportKeys';
import { LONG_MESSAGE, hasProgress, isReportsView, reportViewOptions, reportsCountText, reviewLink, typeText, type ReportsView } from '../../features/reports/reportsAdmin';
import { useReportChange, type ReportChange } from '../../features/reports/useReports';
import { usePageTitle } from '../../hooks/usePageTitle';
import { useClampPage } from '../../hooks/useClampPage';
import { useUrlState } from '../../hooks/useUrlState';

const PAGE_SIZE = 50;
const NO_COUNTS: ReportsPage['counts'] = { new: 0, done: 0 };

const EMPTY: Record<ReportsView, { icon: IconName; title: string; body?: string }> = {
  new: { icon: 'check', title: 'No new reports.', body: 'When a reader presses Looks wrong on a duty, it shows here.' },
  done: { icon: 'flag', title: 'No reports are done yet.' },
  all: { icon: 'flag', title: 'No reader has reported an error yet.' },
};

const actionId = (r: ReportView) => `report-action-${r.id}`;
const SWITCH_ID = 'reports-switch';

/** What readers sent with Looks wrong, newest first: what they picked, the masked contact with Reveal, and the status with a note for the reader. */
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

  // A row that stays in this view (any change in All; Received to Being checked in New) keeps the keyboard. One that
  // leaves (closed from New, reopened from Done) hands it to the next row's first action, else back to the switch.
  const change = useReportChange((r, c) => {
    const next = staysIn(view, c.to) ? r : items[items.findIndex((x) => x.id === r.id) + 1] ?? items.find((x) => x.id !== r.id);
    const target = next ? `#${actionId(next)} button` : `#${SWITCH_ID} [aria-checked="true"]`;
    setTimeout(() => document.querySelector<HTMLElement>(target)?.focus(), 0);
  });
  const saving = change.isPending ? change.variables?.report.id : undefined;
  const { mutate: send } = change;
  const mutate = useCallback((c: ReportChange, saved?: () => void) => send(c, { onSuccess: saved }), [send]);
  const phase2 = items.some(hasProgress);
  const typed = items.some((r) => r.type);
  const columns = useMemo(() => reportColumns({ view, phase2, typed }, mutate, saving), [view, phase2, typed, mutate, saving]);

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
                       searchText={(r) => `${r.obligationTitle ?? ''} ${r.documentTitle ?? ''} ${r.message} ${typeText(r) ?? ''}`}
                       searchPlaceholder="Search this page" emptyText="No reports on this page match." />
            <ServerPager page={page} total={q.data!.total} size={PAGE_SIZE} onPage={setPage} />
          </>}
        </Card>
      )}
      <p className="muted small">
        Readers send these from the Looks wrong button on a duty, and follow them on a tracking page that shows the status and
        your note, never their contact. Set Fixed or Checked, no change once you have checked the duty. Closed reports stay
        here, under Done; a reader's contact is deleted 90 days after the report is closed.
      </p>
    </div>
  );
}

const NONE: ReportView[] = [];

/** Whether a report is still listed under this view after its status changes to `to` (no `to`: Mark done or Reopen). */
function staysIn(view: ReportsView, to?: ReportState): boolean {
  if (view === 'all') return true;
  if (!to) return false;
  const closed = to === 'fixed' || to === 'no_change' || to === 'done';
  return view === 'done' ? closed : !closed;
}

type ColumnOptions = { view: ReportsView; phase2: boolean; typed: boolean };

/** `saving`: the report being changed now, whose buttons wait. */
function reportColumns({ view, phase2, typed }: ColumnOptions, onChange: (c: ReportChange, saved?: () => void) => void, saving?: number): Column<ReportView>[] {
  const columns: Column<ReportView>[] = [
    { key: 'duty', header: 'Duty', narrow: 'title', render: (r) => <DutyCell report={r} /> },
  ];
  if (typed) columns.push({ key: 'type', header: 'What looks wrong', render: (r) => typeText(r) ?? <span className="muted">Not given</span> });
  columns.push(
    { key: 'message', header: 'Message', narrow: 'full', render: (r) => <MessageCell message={r.message} /> },
    { key: 'from', header: 'From', render: (r) => <ContactCell report={r} /> },
    { key: 'sent', header: 'Sent', width: '130px', sortValue: (r) => r.createdAt,
      render: (r) => <time dateTime={r.createdAt} title={fmtDateTime(r.createdAt)}>{fmtFromNow(r.createdAt)}</time> },
  );
  // Phase 2 statuses differ within New and Done too, so the column always shows; an older server's only in All.
  if (phase2 || view === 'all') {
    columns.push({ key: 'status', header: 'Status', width: '150px',
      render: (r) => <><ReportStatusBadge report={r} />{r.statusNote && <span className="cell-sub">Note: {r.statusNote}</span>}</> });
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
      {title ? <Link to={reviewLink({ obligationCode: r.obligationCode, reviewed: !!r.reviewed })} className="cell-title">{title}</Link> : <span className="cell-title">Duty no longer exists</span>}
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

function ReportActions({ report: r, onChange, busy }: { report: ReportView; onChange: (c: ReportChange, saved?: () => void) => void; busy: boolean }) {
  const title = dutyTitle(r) ?? 'a duty that no longer exists';
  return (
    <div className="cell-actions" id={actionId(r)}>
      <ReportStatusControl report={r} onChange={onChange} busy={busy} title={title} />
      {dutyTitle(r) && <LinkButton size="sm" variant="ghost" to={reviewLink({ obligationCode: r.obligationCode, reviewed: !!r.reviewed })}
                                   aria-label={`Open in review: ${title}`}>Open in review</LinkButton>}
    </div>
  );
}
