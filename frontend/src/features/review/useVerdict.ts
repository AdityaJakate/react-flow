import { useMutation, useQueryClient, type QueryClient } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { adminApi, type NewDuty, type ReviewItem, type VerdictRequest, type VerdictResult } from '../../api/admin';
import { isSignedOut } from '../../api/errors';
import { invalidateReports } from '../reports/reportKeys';
import { reviewKeys } from './useReviewMutation';

/** An older server has no verdicts (404 or 405 on the path). */
const noVerdicts = (e: unknown) => e instanceof ApiError && (e.status === 404 || e.status === 405);

/** What a failed verdict says: the server's own words for a bad request or a conflict, else try again. */
export function verdictError(e: unknown): string {
  if (e instanceof ApiError) {
    if (e.status === 401) return 'You were signed out. Sign in again.';
    if ((e.status === 400 || e.status === 409) && e.message) return e.message;
  }
  return "Couldn't save. Try again.";
}

/**
 * Everything a verdict can change: the queue, the duty and its record, both check queues, batch lines and reports.
 * `allDuties`: every duty's item and history, for a verdict that changes duties it can't name (a failed second check on
 * a merge brings the merged duties back, and the server names them only in its message).
 */
export async function refreshAfterVerdict(qc: QueryClient, codes: string[], documentCode?: string, allDuties = false) {
  await Promise.all([
    qc.invalidateQueries({ queryKey: reviewKeys.queue }),
    ...(allDuties
      ? [qc.invalidateQueries({ queryKey: reviewKeys.items }), qc.invalidateQueries({ queryKey: reviewKeys.histories })]
      : codes.flatMap((c) => [qc.invalidateQueries({ queryKey: reviewKeys.item(c) }), qc.invalidateQueries({ queryKey: reviewKeys.history(c) })])),
    qc.invalidateQueries({ queryKey: reviewKeys.secondChecks }),
    qc.invalidateQueries({ queryKey: reviewKeys.auditQueue }),
    qc.invalidateQueries({ queryKey: reviewKeys.stats }),
    ...(documentCode ? [qc.invalidateQueries({ queryKey: reviewKeys.batch(documentCode) }), qc.invalidateQueries({ queryKey: reviewKeys.sentences(documentCode) })] : []),
    invalidateReports(qc),
  ]);
}

/**
 * A verdict on one duty, sent with the fingerprint of the AI line the editor saw, so a line that changed meanwhile is
 * refused. On an older server, Accept and Take back still go through the old review endpoint.
 */
export function useVerdict(item: ReviewItem, onDone: (result: VerdictResult, request: VerdictRequest) => void) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (v: VerdictRequest): Promise<VerdictResult> => {
      try {
        return await adminApi.verdict(item.code, item.aiLineSha ? { ...v, aiLineSha: item.aiLineSha } : v);
      } catch (e) {
        if (noVerdicts(e) && (v.verdict === 'accept' || v.verdict === 'take_back')) {
          await adminApi.setReviewed(item.code, v.verdict === 'accept');
          return { code: item.code, verdict: v.verdict, created: [], retired: [] };
        }
        if (noVerdicts(e)) throw new ApiError(400, "This server can't save this verdict yet. Only Accept and Take back work here.");
        throw e;
      }
    },
    onSuccess: async (result, v) => {
      onDone(result, v);
      // A failed second check may undo a merge: the duties it brings back are named only in the message.
      await refreshAfterVerdict(qc, [item.code, ...result.created, ...result.retired], item.documentCode, v.verdict === 'second_check_fail');
    },
    onError: (e) => { if (isSignedOut(e)) qc.invalidateQueries({ queryKey: ['me'] }); },
  });
}

/** A missed duty added to the item's document. */
export function useAddDuty(item: ReviewItem, onDone: (result: VerdictResult) => void) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (d: NewDuty) => adminApi.addDuty(item.documentCode, d),
    onSuccess: async (result) => {
      onDone(result);
      await refreshAfterVerdict(qc, result.created, item.documentCode);
    },
    onError: (e) => { if (isSignedOut(e)) qc.invalidateQueries({ queryKey: ['me'] }); },
  });
}
