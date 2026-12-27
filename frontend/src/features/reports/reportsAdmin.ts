import type { ReportStatus, ReportView, ReportsFilter, ReportsPage } from '../../api/admin';
import { countOf } from '../../api/format';

export type ReportsView = ReportsFilter['status'];
export const REPORT_VIEWS: ReportsView[] = ['new', 'done', 'all'];
export const isReportsView = (v?: string): v is ReportsView => REPORT_VIEWS.includes(v as ReportsView);

const viewTotal = (view: ReportsView, counts: ReportsPage['counts']) => (view === 'all' ? counts.new + counts.done : counts[view]);

/** The switch's options, each with its count. */
export const reportViewOptions = (counts: ReportsPage['counts']) => [
  { value: 'new' as const, label: `New (${counts.new.toLocaleString('en-IN')})` },
  { value: 'done' as const, label: `Done (${counts.done.toLocaleString('en-IN')})` },
  { value: 'all' as const, label: `All (${viewTotal('all', counts).toLocaleString('en-IN')})` },
];

/** "3 new reports", "12 done reports", "15 reports". */
export function reportsCountText(view: ReportsView, counts: ReportsPage['counts']): string {
  const n = viewTotal(view, counts);
  if (view === 'new') return countOf(n, 'new report', 'new reports');
  if (view === 'done') return countOf(n, 'done report', 'done reports');
  return countOf(n, 'report', 'reports');
}

/** The review screen, open at the duty, under Reviewed when the duty is reviewed. */
export function reviewLink(r: Pick<ReportView, 'obligationCode' | 'reviewed'>): string {
  const p = new URLSearchParams({ ob: r.obligationCode });
  if (r.reviewed) p.set('state', 'reviewed');
  return `/admin/review?${p}`;
}

/** The subnav's badge: the number, or 99+ above 99. */
export const badgeCount = (n: number) => (n > 99 ? '99+' : String(n));

/** What a press of Mark done or Reopen sets, and what the toast says after. */
export const REPORT_CHANGE: Record<ReportStatus, { to: ReportStatus; done: string }> = {
  new: { to: 'done', done: 'Report marked done.' },
  done: { to: 'new', done: "Report reopened. It's under New again." },
};

/** Messages longer than this are cut to two lines, with Read all to open the rest. */
export const LONG_MESSAGE = 160;
