import { useMutation, useQueryClient } from '@tanstack/react-query';
import { isSignedOut } from '../../api/errors';
import { useAnnounce } from '../../components/ui';
import { invalidateReports } from '../reports/reportKeys';

/** Query keys of the review screen, so every save refreshes the same things. */
export const reviewKeys = {
  queue: ['review-queue'] as const,
  /** Every duty's item, or every duty's history: the prefixes of `item` and `history`. */
  items: ['review-item'] as const,
  histories: ['review-history'] as const,
  item: (code: string) => ['review-item', code] as const,
  reports: (code: string) => ['review-reports', code] as const,
  history: (code: string) => ['review-history', code] as const,
  secondChecks: ['second-checks'] as const,
  auditQueue: ['audit-queue'] as const,
  stats: ['review-stats'] as const,
  batch: (document: string) => ['batch-accept', document] as const,
  sentences: (document: string) => ['duty-sentences', document] as const,
};

/**
 * A save on the review screen: says `done` in the live region, then refreshes the duty, the queue and the Reports tab. A 401 means the
 * editor's session ended, so the sign-in form comes back.
 */
export function useReviewMutation<V>(code: string, save: (v: V) => Promise<unknown>, done = 'Saved') {
  const qc = useQueryClient();
  const announce = useAnnounce();
  return useMutation({
    mutationFn: save,
    onSuccess: async () => {
      announce(done);
      await Promise.all([
        qc.invalidateQueries({ queryKey: reviewKeys.item(code) }),
        qc.invalidateQueries({ queryKey: reviewKeys.reports(code) }),
        qc.invalidateQueries({ queryKey: reviewKeys.queue }),
        qc.invalidateQueries({ queryKey: reviewKeys.history(code) }),
        invalidateReports(qc),
      ]);
    },
    onError: (e) => { if (isSignedOut(e)) qc.invalidateQueries({ queryKey: ['me'] }); },
  });
}
