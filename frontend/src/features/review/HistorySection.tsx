import { useQuery } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { adminApi } from '../../api/admin';
import { fmtInstant } from '../../api/format';
import { Badge, ErrorState, Loading } from '../../components/ui';
import { reviewKeys } from './useReviewMutation';
import { aiCheckChip, changeLines, historyLine, lockedText } from './verdicts';

/**
 * The duty's review record, newest first: each verdict with who, when, the reason, the note and what changed, and the
 * AI checker's answers. Nothing is ever erased: taking a review back adds a row. An older server keeps no record.
 */
export function HistorySection({ code }: { code: string }) {
  const q = useQuery({ queryKey: reviewKeys.history(code), queryFn: () => adminApi.history(code), retry: false });
  const older = q.error instanceof ApiError && q.error.status === 404;
  return (
    <section className="review-section" aria-labelledby={`history-${code}`}>
      <h3 className="sub" id={`history-${code}`}>History</h3>
      {q.isLoading ? <Loading label="Loading the history" /> : older ? <p className="muted">This server doesn't keep a review record yet.</p>
        : q.error ? <ErrorState error={q.error} /> : (() => {
          const h = q.data!;
          const locked = lockedText(h.lockedFields);
          return <>
            {locked && <p className="small">{locked}</p>}
            {h.replacedBy && h.replacedBy.length > 0 && <p className="small">Replaced by {h.replacedBy.join(', ')}.</p>}
            {h.items.length === 0 ? <p className="muted">No one has decided on this line yet.</p> : (
              <ol className="history-list">
                {h.items.map((r) => (
                  <li key={r.id}>
                    <p className="history-head"><strong>{historyLine(r)}</strong>{r.reasonLabel && <> · {r.reasonLabel}</>}{r.batchId && <Badge>Batch</Badge>}</p>
                    {r.note && <p className="small">{r.note}</p>}
                    {changeLines(r.changes).length > 0 && <ul className="small bullets">{changeLines(r.changes).map((l) => <li key={l}>{l}</li>)}</ul>}
                    {r.relatedCodes && r.relatedCodes.length > 0 && <p className="small muted">With {r.relatedCodes.join(', ')}</p>}
                  </li>
                ))}
              </ol>
            )}
            {(h.aiChecks ?? []).length > 0 && <>
              <h4 className="sub">AI checker</h4>
              <ul className="history-list">
                {h.aiChecks!.map((a, i) => {
                  const chip = aiCheckChip(a)!;
                  return <li key={`${a.at ?? ''}-${i}`}><Badge tone={chip.tone} pill>{chip.text}</Badge>
                    <span className="small muted"> {[a.reason, a.model, a.at && fmtInstant(a.at)].filter(Boolean).join(' · ')}</span></li>;
                })}
              </ul>
            </>}
          </>;
        })()}
    </section>
  );
}
