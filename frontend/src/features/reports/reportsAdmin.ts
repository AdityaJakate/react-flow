import type { ReportStatus, ReportView, ReportsFilter, ReportsPage } from '../../api/admin';
import { countOf, fmtDate } from '../../api/format';
import type { ReportProgress } from '../../api/types';
import type { Tone } from '../../components/ui';
import { reportTypeLabel } from './report';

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

/** The four statuses an editor sets on a phase 2 server, with the server's own words. */
export const REPORT_STATUSES: { value: ReportProgress; label: string; tone: Tone }[] = [
  { value: 'received', label: 'Received', tone: 'amber' },
  { value: 'being_checked', label: 'Being checked', tone: 'blue' },
  { value: 'fixed', label: 'Fixed', tone: 'green' },
  { value: 'no_change', label: 'Checked, no change', tone: 'neutral' },
];

/** A phase 2 report (one of the four statuses), as against an older server's new or done. */
export const hasProgress = (r: Pick<ReportView, 'status'>) => REPORT_STATUSES.some((x) => x.value === r.status);

/** The status in words and its colour, for both kinds of server. */
export function statusBadge(r: Pick<ReportView, 'status' | 'statusLabel'>): { tone: Tone; text: string } {
  const known = REPORT_STATUSES.find((x) => x.value === r.status);
  if (known) return { tone: known.tone, text: r.statusLabel ?? known.label };
  return r.status === 'done' ? { tone: 'green', text: 'Done' } : { tone: 'amber', text: 'New' };
}

/** What the reader picked, in the server's words where it sends them. Older servers: none. */
export const typeText = (r: Pick<ReportView, 'type' | 'typeLabel'>) => (r.type ? r.typeLabel ?? reportTypeLabel(r.type) : undefined);

/** How an editor sees the contact: masked on phase 2 servers, as typed on older ones, or undefined when none was given. */
export const contactShown = (r: Pick<ReportView, 'contactMasked' | 'contact' | 'hasContact'>) =>
  r.contactMasked ?? r.contact ?? (r.hasContact ? 'Given, hidden' : undefined);

/** "Deleted on 28 Mar 2027" once the report is closed and the date is set. */
export const deleteAfterText = (deleteAfter?: string | null) => (deleteAfter ? `Contact deleted on ${fmtDate(deleteAfter)}` : undefined);

/** Messages longer than this are cut to two lines, with Read all to open the rest. */
export const LONG_MESSAGE = 160;
