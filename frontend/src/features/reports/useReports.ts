import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi, type ReportState, type ReportView } from '../../api/admin';
import { ApiError } from '../../api/client';
import { isSignedOut } from '../../api/errors';
import { notify } from '../../components/ui';
import { reviewKeys } from '../review/useReviewMutation';
import { REPORT_CHANGE, statusBadge } from './reportsAdmin';
import { invalidateReports, reportKeys } from './reportKeys';

/** How many reports are new, for the subnav's badge. Read again every minute. */
export function useNewReportsCount() {
  return useQuery({
    queryKey: reportKeys.count,
    queryFn: () => adminApi.reports({ status: 'new', size: 1 }),
    select: (d) => d.counts.new,
    refetchInterval: 60_000,
  });
}

/** A status to set, with the note the reader sees (phase 2). Without `to`, an older server's Mark done or Reopen. */
export type ReportChange = { report: ReportView; to?: ReportState; note?: string };

const changeTo = ({ report, to }: ReportChange): ReportState => to ?? (report.status === 'done' ? REPORT_CHANGE.done.to : REPORT_CHANGE.new.to);
const changeDone = (c: ReportChange) => (c.to ? `Status set: ${statusBadge({ status: c.to }).text}.` : REPORT_CHANGE[c.report.status === 'done' ? 'done' : 'new'].done);

/**
 * Sets a report's status (or, on an older server, Mark done or Reopen), refreshes the list, the badge and the duty's own
 * reports, then says so.
 */
export function useReportChange(onDone?: (report: ReportView, change: ReportChange) => void) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (c: ReportChange) => (c.to ? adminApi.setReportStatus(c.report.id, c.to, c.note ?? '') : adminApi.setReportStatus(c.report.id, changeTo(c))),
    onSuccess: async (_, c) => {
      const r = c.report;
      notify.success(changeDone(c));
      await Promise.all([
        invalidateReports(qc),
        qc.invalidateQueries({ queryKey: reviewKeys.reports(r.obligationCode) }),
        qc.invalidateQueries({ queryKey: reviewKeys.queue }),
      ]);
      onDone?.(r, c);
    },
    onError: (e) => {
      if (isSignedOut(e)) qc.invalidateQueries({ queryKey: ['me'] });
      // A 400 says what is wrong (such as a note over 500 characters); anything else is worth another try.
      notify.error(e instanceof ApiError && e.status === 400 ? e.message : "Couldn't update the report. Try again.");
    },
  });
}
