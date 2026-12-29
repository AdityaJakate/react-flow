import { useRef } from 'react';
import { Link } from 'react-router-dom';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import { adminApi, type ReviewItem, type ReviewState, type VerdictRequest, type VerdictResult } from '../../api/admin';
import { Badge, Card, EmptyState, ErrorState, Loading, Segmented, ServerPager, Toggle, notify } from '../../components/ui';
import { useNewReportsCount } from '../../features/reports/useReports';
import { ReviewDetail, type DetailHandle } from '../../features/review/ReviewDetail';
import { ReviewQueueList, queueRowId } from '../../features/review/ReviewQueueList';
import { REVIEW_STATES, documentCountText, emptyQueueText, nextAfter, nextToCheck, queueCountText } from '../../features/review/review';
import { reviewKeys } from '../../features/review/useReviewMutation';
import { usePageShortcuts } from '../../features/review/useShortcuts';
import { SHORTCUTS_LINE, progressText } from '../../features/review/verdicts';
import { usePageTitle } from '../../hooks/usePageTitle';
import { useClampPage } from '../../hooks/useClampPage';
import { useUrlState } from '../../hooks/useUrlState';

const PAGE_SIZE = 20;
const REPORTS_HINT = 'A duty has reports when a reader pressed Looks wrong on it. Open and closed reports both count.';
const RISK_LINE = 'Riskiest first: dated duties, returns, prohibitions, penalty-linked themes and reader reports.';

/**
 * The editors' review workbench: the riskiest lines first, or one document's lines in order, with RBI's text beside the
 * AI line, the verdicts, and single-key shortcuts (listed on screen, ignored while typing). `?ob=CODE` opens a duty by
 * its code, whether or not it is on this page of the list.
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
  const mode = document ? 'document' as const : undefined;

  const meta = useQuery({ queryKey: ['meta'], queryFn: api.meta, staleTime: 3600_000 });
  const docs = useQuery({ queryKey: ['admin-docs'], queryFn: adminApi.documents, staleTime: 600_000 });
  const me = useQuery({ queryKey: ['me'], queryFn: adminApi.me, retry: false, staleTime: 60_000 });
  // Document mode lists every live line of the document, checked or not, so it has no To check / Reviewed tabs.
  const listState = mode ? undefined : state;
  const queue = useQuery({
    queryKey: [...reviewKeys.queue, { state: listState, entityType, document, withReports, page, mode }],
    queryFn: () => adminApi.reviewQueue({ ...(listState ? { state: listState } : {}), entityType, document, withReports, page, size: PAGE_SIZE, ...(mode ? { mode } : {}) }),
    placeholderData: keepPreviousData,
  });
  const items = queue.data?.items ?? NONE;
  const total = queue.data?.total ?? 0;
  const progress = queue.data?.progress;
  const setPage = (p: number) => set({ page: p ? String(p) : undefined });
  useClampPage({ loaded: queue.isSuccess && !queue.isPlaceholderData, empty: items.length === 0, page, total, size: PAGE_SIZE, onPage: setPage });

  const root = useRef<HTMLDivElement>(null);
  const detail = useRef<DetailHandle>(null);
  const openCode = (code?: string) => set({ ob: code });
  const move = (step: 1 | -1) => {
    if (items.length === 0) return;
    const i = items.findIndex((x) => x.code === open);
    const next = i < 0 ? (step === 1 ? 0 : items.length - 1) : Math.min(items.length - 1, Math.max(0, i + step));
    openCode(items[next].code);
  };
  usePageShortcuts(root, {
    j: () => move(1), k: () => move(-1),
    a: () => detail.current?.accept(), e: () => detail.current?.saveEdit(), r: () => detail.current?.reject(),
    s: () => detail.current?.split(), n: () => detail.current?.addMissed(),
  });

  const decided = (item: ReviewItem, result: VerdictResult, request: VerdictRequest) => {
    const onPage = items.some((x) => x.code === item.code);
    // A document's list holds its checked lines too: go on to the next one still to check.
    const next = mode ? nextToCheck(items, item.code) : nextAfter(items, item.code);
    openCode(next?.code);
    // A duty opened from Reports by its code may not be on this page; then the detail just closes.
    const body = !onPage ? undefined : next ? `Next: ${next.title}` : mode ? 'Nothing left to check in this document.' : 'Nothing left with these filters.';
    notify.success(result.message ?? DONE_TEXT[request.verdict], body);
    // The next line's heading takes the keyboard when it opens; with none, the queue does.
    if (!next) setTimeout(() => window.document.getElementById(QUEUE_ID)?.focus(), 0);
  };

  const filter = (patch: Record<string, string | undefined>) => set({ ...patch, page: undefined });
  const back = () => {
    set({ ob: undefined });
    if (open) setTimeout(() => window.document.getElementById(queueRowId(open))?.focus(), 0);
  };
  const empty = mode ? { title: withReports ? 'No duties with reports in this document.' : 'No duties in this document.' } : emptyQueueText(state, withReports);
  const docTitle = document && (items[0]?.documentTitle ?? docs.data?.find((d) => d.code === document)?.title);

  return (
    <div className="stack" ref={root}>
      <ReviewHeader />
      <div className="review-filters">
        {!mode && <Segmented label="Duties" options={REVIEW_STATES} value={state}
                   onChange={(v) => set({ state: v === 'reviewed' ? v : undefined, page: undefined, ob: undefined })} />}
        <label className="inline-select">Entity type
          <select value={entityType ?? ''} onChange={(e) => filter({ entityType: e.target.value })}>
            <option value="">All types</option>
            {meta.data?.entityTypes.map((t) => <option key={t.code} value={t.code}>{t.name}</option>)}
          </select></label>
        <label className="inline-select">Document
          <select value={document ?? ''} onChange={(e) => filter({ document: e.target.value })}>
            <option value="">All documents, riskiest first</option>
            {docs.data?.map((d) => <option key={d.code} value={d.code}>{d.title}</option>)}
          </select></label>
        <Toggle checked={withReports} onChange={(on) => filter({ reports: on ? '1' : undefined })} label="Only duties with reports" hint={REPORTS_HINT} />
        <p className="small count-line" aria-live="polite">{!queue.data ? '' : mode ? documentCountText(total, withReports) : queueCountText(total, state, withReports)}</p>
      </div>
      {queue.isLoading ? <Loading /> : queue.error ? <ErrorState error={queue.error} /> : (
        <div className={`review-layout ${open ? 'has-detail' : ''}`}>
          <Card className="review-queue" padded={false} id={QUEUE_ID}>
            <p className="small queue-note">
              {document
                ? <>{docTitle ?? document}{progress && <> · <strong>{progressText(progress)}</strong></>} · in register order</>
                : state === 'reviewed' ? 'Newest review first.' : RISK_LINE}
            </p>
            {items.length === 0 ? <EmptyState icon="check" title={empty.title}>{empty.body}</EmptyState> : (
              <ReviewQueueList items={items} state={state} document={!!mode} current={open} onOpen={openCode} />
            )}
            <ServerPager page={page} total={total} size={PAGE_SIZE} onPage={setPage} />
            <p className="small muted shortcuts-line">Keys: {SHORTCUTS_LINE}. They don't work while you type in a field.</p>
          </Card>
          {open ? (
            <Card className="review-detail-card">
              <ReviewDetail ref={detail} code={open} onBack={back} onDecided={decided} me={me.data?.username}
                            onWorkDocument={document ? undefined : (code) => set({ document: code, page: undefined })} />
            </Card>
          ) : <p className="muted review-pick">Pick a duty to check it against RBI's text, or press J.</p>}
        </div>
      )}
    </div>
  );
}

const NONE: ReviewItem[] = [];
const QUEUE_ID = 'review-queue';

const DONE_TEXT: Record<VerdictRequest['verdict'], string> = {
  accept: 'Accepted.', edit: 'Edit saved and locked.', reject: 'Rejected.', split: 'Split.', merge: 'Merged.',
  take_back: 'Review taken back. The duty is under To check again.',
  second_check_pass: 'Second check passed.', second_check_fail: 'Second check failed. The line is back to check.',
};

/** The page's title, and what waits elsewhere: second checks and open reader reports. Each hides on an older server. */
function ReviewHeader() {
  const second = useQuery({ queryKey: [...reviewKeys.secondChecks, 'count'], queryFn: () => adminApi.secondChecks(0, 1), retry: false, staleTime: 60_000 });
  const reports = useNewReportsCount();
  return (
    <div className="review-title-bar">
      <div>
        <h2 className="review-title">Review duties</h2>
        <p className="small muted">Check each AI line against RBI's words, then accept, edit, split, merge or reject it.</p>
      </div>
      <div className="row-meta">
        {second.data && <Link to="/admin/checks"><Badge tone="amber" pill>Second check waiting: {second.data.total.toLocaleString('en-IN')}</Badge></Link>}
        {reports.data !== undefined && <Link to="/admin/reports"><Badge tone="red" pill>Reader reports: {reports.data.toLocaleString('en-IN')}</Badge></Link>}
      </div>
    </div>
  );
}
