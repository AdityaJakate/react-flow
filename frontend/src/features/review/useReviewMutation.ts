import { useMutation, useQueryClient } from '@tanstack/react-query';
import { isSignedOut } from '../../api/errors';
import { useAnnounce } from '../../components/ui';

/** Query keys of the review screen, so every save refreshes the same things. */
export const reviewKeys = {
  queue: ['review-queue'] as const,
  item: (code: string) => ['review-item', code] as const,
  reports: (code: string) => ['review-reports', code] as const,
};

/**
 * A save on the review screen: says `done` in the live region, then refreshes the duty and the queue. A 401 means the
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
      ]);
    },
    onError: (e) => { if (isSignedOut(e)) qc.invalidateQueries({ queryKey: ['me'] }); },
  });
}
