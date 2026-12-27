import { useMemo } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../../api/client';
import { adminApi, type ReviewItem } from '../../api/admin';
import { isSignedOut } from '../../api/errors';
import { Button, Card, EmptyState, ErrorState, Loading, Toggle, useAnnounce } from '../../components/ui';
import { ReviewDetail } from '../../features/review/ReviewDetail';
import { ReviewQueueList, queueRowId } from '../../features/review/ReviewQueueList';
import { nextAfter, queueCountText } from '../../features/review/review';
import { reviewKeys } from '../../features/review/useReviewMutation';
import { usePageTitle } from '../../hooks/usePageTitle';
import { useUrlState } from '../../hooks/useUrlState';

const PAGE_SIZE = 20;
const EMPTY_QUEUE = 'Nothing left to check with these filters';

/** The editors' queue of duties AI wrote and no one has checked, with RBI's text beside each. */
export function AdminReviewPage() {
  usePageTitle('Review duties');
  const { get, set } = useUrlState();
  const entityType = get('entityType');
  const document = get('document');
  const withReports = get('reports') === '1';
  const page = Number(get('page') ?? 0) || 0;
  const open = get('ob');

  const meta = useQuery({ queryKey: ['meta'], queryFn: api.meta, staleTime: 3600_000 });
  const docs = useQuery({ queryKey: ['admin-docs'], queryFn: adminApi.documents, staleTime: 600_000 });
  const queue = useQuery({
    queryKey: [...reviewKeys.queue, { entityType, document, page }],
    queryFn: () => adminApi.reviewQueue({ entityType, document, page, size: PAGE_SIZE }),
    placeholderData: keepPreviousData,
  });
  const all = queue.data?.items ?? NONE;
  const items = useMemo(() => (withReports ? all.filter((x) => x.reportsTotal > 0) : all), [all, withReports]);
  const total = queue.data?.total ?? 0;
  const pages = Math.max(1, Math.ceil(total / PAGE_SIZE));

  const qc = useQueryClient();
  const announce = useAnnounce();
  const mark = useMutation({
    mutationFn: (item: ReviewItem) => adminApi.setReviewed(item.code, true),
    onSuccess: async (_, item) => {
      const next = nextAfter(items, item.code);
      set({ ob: next?.code });
      announce(next ? `Marked reviewed. Next: ${next.title}` : `Marked reviewed. ${EMPTY_QUEUE}`);
      await qc.invalidateQueries({ queryKey: reviewKeys.queue });
      qc.invalidateQueries({ queryKey: reviewKeys.item(item.code) });
    },
    onError: (e) => { if (isSignedOut(e)) qc.invalidateQueries({ queryKey: ['me'] }); },
  });

  const filter = (patch: Record<string, string | undefined>) => set({ ...patch, page: undefined });
  const back = () => {
    set({ ob: undefined });
    if (open) setTimeout(() => window.document.getElementById(queueRowId(open))?.focus(), 0);
  };

  return (
    <div className="stack">
      <div className="review-filters">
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
        <Toggle checked={withReports} onChange={(on) => set({ reports: on ? '1' : undefined })} label="Only duties with reports" />
        <p className="small count-line" aria-live="polite">{queue.data ? queueCountText(total, 'unchecked', withReports ? items.length : undefined) : ''}</p>
      </div>
      {queue.isLoading ? <Loading /> : queue.error ? <ErrorState error={queue.error} /> : (
        <div className={`review-layout ${open ? 'has-detail' : ''}`}>
          <Card className="review-queue" padded={false}>
            {items.length === 0 ? <EmptyState icon="check" title={EMPTY_QUEUE} /> : (
              <ReviewQueueList items={items} current={open} onOpen={(code) => { mark.reset(); set({ ob: code }); }} />
            )}
            {pages > 1 && (
              <div className="dt-foot">
                <span>Page {page + 1} of {pages}</span>
                <div className="dt-pager">
                  <Button size="sm" disabled={page === 0} onClick={() => set({ page: page - 1 ? String(page - 1) : undefined })}>Previous</Button>
                  <Button size="sm" disabled={page >= pages - 1} onClick={() => set({ page: String(page + 1) })}>Next</Button>
                </div>
              </div>
            )}
          </Card>
          {open ? (
            <Card className="review-detail-card">
              <ReviewDetail code={open} onBack={back} onMarkReviewed={(item) => mark.mutate(item)} marking={mark.isPending}
                            markError={mark.isError ? "Couldn't mark it reviewed. Try again." : undefined} />
            </Card>
          ) : <p className="muted review-pick">Pick a duty to check it against RBI's text.</p>}
        </div>
      )}
    </div>
  );
}

const NONE: ReviewItem[] = [];
