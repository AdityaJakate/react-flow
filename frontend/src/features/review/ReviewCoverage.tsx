import type { ReviewCoverage } from '../../api/types';
import { Card, ErrorState, Loading } from '../../components/ui';
import { checkedText, coverageLine, targetText } from './coverage';
import { useReviewCoverage } from './useReviewCoverage';

/** The line on an entity type card: how much of its register an editor has checked. Nothing without live duties. */
export function ReviewCoverageLine({ row }: { row?: ReviewCoverage }) {
  const line = row && coverageLine(row);
  return line ? <span className="small review-coverage">{line}</span> : null;
}

/** A thin bar for the share checked. Decoration only: the figure beside it says the same. */
function CheckedBar({ percent }: { percent: number }) {
  return <span className="coverage-bar" aria-hidden><span style={{ width: `${Math.min(100, Math.max(0, percent))}%` }} /></span>;
}

/** Help's table of how much an editor has checked, per entity type. */
export function ReviewCoverageCard() {
  const q = useReviewCoverage();
  return (
    <Card title="How much an editor has checked">
      {q.isLoading ? <Loading /> : q.error ? <ErrorState error={q.error} /> : (
        <>
          <div className="dt-scroll">
            <table className="plain-table">
              <caption className="sr-only">Duties checked by an editor, per entity type</caption>
              <thead><tr><th scope="col">Entity type</th><th scope="col" className="is-right">Duties</th><th scope="col">Checked</th><th scope="col">Target</th></tr></thead>
              <tbody>
                {q.data!.map((r) => (
                  <tr key={r.entityType}>
                    <th scope="row">{r.name}</th>
                    <td className="is-right">{r.liveDuties.toLocaleString('en-IN')}</td>
                    <td><span className="checked-cell">{checkedText(r)}<CheckedBar percent={r.percent} /></span></td>
                    <td>{targetText(r) ?? <span className="muted">None set</span>}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p className="small muted">Everything else is marked “AI draft · not checked” or “Passed automatic checks · not read by a person”.</p>
        </>
      )}
    </Card>
  );
}
