import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../../api/client';
import { adminApi, type ReviewItem, type ReviewState } from '../../api/admin';
import { isSignedOut } from '../../api/errors';
import { Card, EmptyState, ErrorState, Loading, Segmented, ServerPager, Toggle, notify } from '../../components/ui';
import { invalidateReports } from '../../features/reports/reportKeys';
import { ReviewDetail } from '../../features/review/ReviewDetail';
import { ReviewQueueList, queueRowId } from '../../features/review/ReviewQueueList';
import { REVIEW_STATES, emptyQueueText, nextAfter, queueCountText } from '../../features/review/review';
import { reviewKeys } from '../../features/review/useReviewMutation';
import { usePageTitle } from '../../hooks/usePageTitle';
import { useClampPage } from '../../hooks/useClampPage';
import { useUrlState } from '../../hooks/useUrlState';

const PAGE_SIZE = 20;
const REPORTS_HINT = 'A duty has reports when a reader pressed Report an error on it. New and done reports both count.';

/**
 * The editors' duties: those AI wrote that no one has checked, or those reviewed, with RBI's text beside each.
 * `?ob=CODE` opens a duty by its code, whether or not it is on this page of the list.
 */
export function AdminReviewPage() {
  usePageTitle('Review duties');
  const { get, set } = useUrlState();
  const state: ReviewState = get('state') === 'reviewed' ? 'reviewed' : 'unchecked';
  const entityType = get('entityType');
  const document = get('document');
  const withReports = get('reports') === '1';
  const page = Number(get('page') ?? 0) || 0;
  const open = get('ob');

  const meta = useQuery({ queryKey: ['meta'], queryFn: api.meta, staleTime: 3600_000 });
  const docs = useQuery({ queryKey: ['admin-docs'], queryFn: adminApi.documents, staleTime: 600_000 });
  const queue = useQuery({
    queryKey: [...reviewKeys.queue, { state, entityType, document, withReports, page }],
    queryFn: () => adminApi.reviewQueue({ state, entityType, document, withReports, page, size: PAGE_SIZE }),
    placeholderData: keepPreviousData,
  });
  const items = queue.data?.items ?? NONE;
  const total = queue.data?.total ?? 0;
  const setPage = (p: number) => set({ page: p ? String(p) : undefined });
  useClampPage({ loaded: queue.isSuccess && !queue.isPlaceholderData, empty: items.length === 0, page, total, size: PAGE_SIZE, onPage: setPage });
  const review = useSetReviewed(items, (next) => set({ ob: next?.code }));

  const filter = (patch: Record<string, string | undefined>) => set({ ...patch, page: undefined });
  const back = () => {
    set({ ob: undefined });
    if (open) setTimeout(() => window.document.getElementById(queueRowId(open))?.focus(), 0);
  };
  const empty = emptyQueueText(state, withReports);

  return (
    <div className="stack">
      <div className="review-filters">
        <Segmented label="Duties" options={REVIEW_STATES} value={state}
                   onChange={(v) => set({ state: v === 'reviewed' ? v : undefined, page: undefined, ob: undefined })} />
        <label className="inline-select">Entity type
          <select value={entityType ?? ''} onChange={(e) => filter({ entityType: e.target.value })}>
            <option value="">All types</option>
            {meta.data?.entityTypes.map((t) => <option key={t.code} value={t.code}>{t.name}</option>)}
          </select></label>
        <label className="inline-select">Document
          <select value={document ?? ''} onChange={(e) => filter({ document: e.target.value })}>
            <option value="">All documents</option>
            {docs.data?.map((d) => <option key={d.code} value={d.code}>{d.title}</option>)}
          </select></label>
        <Toggle checked={withReports} onChange={(on) => filter({ reports: on ? '1' : undefined })} label="Only duties with reports" hint={REPORTS_HINT} />
        <p className="small count-line" aria-live="polite">{queue.data ? queueCountText(total, state, withReports) : ''}</p>
      </div>
      {queue.isLoading ? <Loading /> : queue.error ? <ErrorState error={queue.error} /> : (
        <div className={`review-layout ${open ? 'has-detail' : ''}`}>
          <Card className="review-queue" padded={false}>
            {state === 'reviewed' && items.length > 0 && <p className="muted small queue-note">Newest review first.</p>}
            {items.length === 0 ? <EmptyState icon="check" title={empty.title}>{empty.body}</EmptyState> : (
              <ReviewQueueList items={items} state={state} current={open} onOpen={(code) => { review.reset(); set({ ob: code }); }} />
            )}
            <ServerPager page={page} total={total} size={PAGE_SIZE} onPage={setPage} />
          </Card>
          {open ? (
            <Card className="review-detail-card">
              <ReviewDetail code={open} onBack={back} onSetReviewed={(item, reviewed) => review.mutate({ item, reviewed })}
                            saving={review.isPending} saveError={review.isError ? saveErrorText(review.variables?.reviewed) : undefined} />
            </Card>
          ) : <p className="muted review-pick">Pick a duty to check it against RBI's text.</p>}
        </div>
      )}
    </div>
  );
}

const NONE: ReviewItem[] = [];

const saveErrorText = (reviewed?: boolean) => (reviewed === false ? "Couldn't take the review back. Try again." : "Couldn't mark it reviewed. Try again.");

/**
 * Mark reviewed, or take a review back. Either way the duty leaves this list, so the next one opens, and a toast
 * says what happened.
 */
function useSetReviewed(items: ReviewItem[], openNext: (next?: ReviewItem) => void) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ item, reviewed }: { item: ReviewItem; reviewed: boolean }) => adminApi.setReviewed(item.code, reviewed),
    onSuccess: async (_, { item, reviewed }) => {
      const onPage = items.some((x) => x.code === item.code);
      const next = nextAfter(items, item.code);
      openNext(next);
      // A duty opened from Reports by its code may not be on this page; then the detail just closes.
      if (reviewed) notify.success('Marked reviewed.', !onPage ? undefined : next ? `Next: ${next.title}` : 'Nothing left to check with these filters.');
      else notify.success('Review taken back. The duty is under To check again.');
      await qc.invalidateQueries({ queryKey: reviewKeys.queue });
      qc.invalidateQueries({ queryKey: reviewKeys.item(item.code) });
      invalidateReports(qc);
    },
    onError: (e) => { if (isSignedOut(e)) qc.invalidateQueries({ queryKey: ['me'] }); },
  });
}
