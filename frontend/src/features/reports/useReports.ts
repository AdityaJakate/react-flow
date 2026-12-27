import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi, type ReportView } from '../../api/admin';
import { isSignedOut } from '../../api/errors';
import { notify } from '../../components/ui';
import { reviewKeys } from '../review/useReviewMutation';
import { REPORT_CHANGE } from './reportsAdmin';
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

/** Mark done, or Reopen: flips the report, refreshes the list, the badge and the duty's own reports, then says so. */
export function useReportChange(onDone?: (report: ReportView) => void) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (r: ReportView) => adminApi.setReportStatus(r.id, REPORT_CHANGE[r.status].to),
    onSuccess: async (_, r) => {
      notify.success(REPORT_CHANGE[r.status].done);
      await Promise.all([
        invalidateReports(qc),
        qc.invalidateQueries({ queryKey: reviewKeys.reports(r.obligationCode) }),
        qc.invalidateQueries({ queryKey: reviewKeys.queue }),
      ]);
      onDone?.(r);
    },
    onError: (e) => {
      if (isSignedOut(e)) qc.invalidateQueries({ queryKey: ['me'] });
      notify.error("Couldn't update the report. Try again.");
    },
  });
}
