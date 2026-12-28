import { useQuery } from '@tanstack/react-query';
import { adminApi, type AiRun } from '../../api/admin';
import { fmtDateTime } from '../../api/format';
import { Badge, Card, ErrorState, Loading } from '../../components/ui';
import { aiRunKeys, droppedCount, droppedReasonsText, keptText, modelText, notOnThisServer, shadowFate } from './aiRuns';

/** Every AI run on the document, newest first: when, which job and model, the prompt version, and what it kept. */
export function AiRunsCard({ code }: { code: string }) {
  const q = useQuery({ queryKey: aiRunKeys.runs(code), queryFn: () => adminApi.aiRuns(code), retry: false });
  return (
    <Card title="AI runs" id="ai-runs" padded={false}>
      {q.isLoading ? <div className="card-body"><Loading label="Loading AI runs" /></div>
        : q.error ? <div className="card-body">{notOnThisServer(q.error) ? <p className="muted">This server doesn't keep AI runs yet.</p> : <ErrorState error={q.error} />}</div>
        : q.data!.length === 0 ? <div className="card-body"><p className="muted">No AI runs recorded for this document yet.</p></div>
        : <RunsTable runs={q.data!} />}
    </Card>
  );
}

function RunsTable({ runs }: { runs: AiRun[] }) {
  return (
    <div className="dt-scroll">
      <table className="plain-table">
        <caption className="sr-only">AI runs on this document, newest first</caption>
        <thead>
          <tr>
            <th scope="col">Date</th><th scope="col">Job</th><th scope="col">Model</th><th scope="col">Prompt version</th>
            <th scope="col">Outcome</th><th scope="col" className="is-right">Duties kept</th><th scope="col">Dropped</th>
          </tr>
        </thead>
        <tbody>
          {runs.map((r) => {
            const dropped = droppedCount(r);
            const reasons = droppedReasonsText(r);
            return (
              <tr key={r.id}>
                <td className="nowrap">{fmtDateTime(r.startedAt)}</td>
                <td>{r.job ?? '—'}{r.shadow && <> <Badge>Shadow</Badge></>}</td>
                <td>{modelText(r)}</td>
                <td>{r.promptVersion ?? '—'}</td>
                <td>
                  {r.outcome ?? 'Running'}
                  {r.stoppedEarly && <div className="cell-sub">Stopped early: {r.stoppedEarly}</div>}
                  {r.error && <div className="cell-sub">{r.error}</div>}
                  {shadowFate(r) && <div className="cell-sub">{shadowFate(r)}</div>}
                </td>
                <td className="is-right">{keptText(r)}</td>
                <td>{dropped ?? '—'}{reasons && <div className="cell-sub">{reasons}</div>}</td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
