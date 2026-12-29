import { Fragment, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { adminApi, type AiRun } from '../../api/admin';
import { fmtDateTime } from '../../api/format';
import { Badge, Card, ErrorState, Loading, TextButton } from '../../components/ui';
import {
  CHAPTER_JOB, aiRunKeys, capHit, droppedCount, droppedReasonsText, groupRuns, keptText, modelText, notOnThisServer, readByChapterText, shadowFate,
  type RunGroup,
} from './aiRuns';

/**
 * Every AI run on the document, newest first: when, which job and model, the prompt version, and what it kept. A long
 * document read chapter by chapter shows as one run, with its chapter calls under it on request.
 */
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
  const [open, setOpen] = useState<number[]>([]);
  const toggle = (id: number) => setOpen((o) => (o.includes(id) ? o.filter((x) => x !== id) : [...o, id]));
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
          {groupRuns(runs).map((g) => {
            const shown = open.includes(g.run.id);
            return (
              <Fragment key={g.run.id}>
                <RunRow r={g.run} group={g} shown={shown} onToggle={() => toggle(g.run.id)} />
                {shown && g.parts.map((p) => <RunRow key={p.id} r={p} part />)}
              </Fragment>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}

/** One run, or (`part`) one chapter's call of a run read chapter by chapter. */
function RunRow({ r, group, part, shown, onToggle }: { r: AiRun; group?: RunGroup; part?: boolean; shown?: boolean; onToggle?: () => void }) {
  const dropped = droppedCount(r);
  const reasons = droppedReasonsText(r);
  const byChapter = group && readByChapterText(group);
  return (
    <tr className={part ? 'run-part' : undefined}>
      <td className="nowrap">{part ? <span className="muted">Chapter call</span> : fmtDateTime(r.startedAt)}</td>
      <td>
        {part ? (r.chunk ?? 'A chapter') : r.job === CHAPTER_JOB ? `Chapter call: ${r.chunk ?? 'a chapter'}` : (r.job ?? '—')}
        {r.shadow && <> <Badge>Shadow</Badge></>}
        {byChapter && <div className="cell-sub">{byChapter}{' '}
          <TextButton aria-expanded={shown} onClick={onToggle}>{shown ? 'Hide the calls' : 'Show the calls'}</TextButton></div>}
      </td>
      <td>{modelText(r)}</td>
      <td>{r.promptVersion ?? '—'}</td>
      <td>
        {r.outcome ?? 'Running'}
        {(group ? capHit(group) : r.capHit) && <div><Badge tone="amber">Hit the 25-duty limit{group?.parts.length ? ' in a chapter' : ''}</Badge></div>}
        {r.stoppedEarly && <div className="cell-sub">Stopped early: {r.stoppedEarly}</div>}
        {r.error && <div className="cell-sub">{r.error}</div>}
        {shadowFate(r) && <div className="cell-sub">{shadowFate(r)}</div>}
      </td>
      <td className="is-right">{keptText(r)}</td>
      <td>{dropped ?? '—'}{reasons && <div className="cell-sub">{reasons}</div>}</td>
    </tr>
  );
}
