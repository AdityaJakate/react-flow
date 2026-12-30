import { Fragment, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { queryOptions, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi, type AccuracyReport, type AccuracyRun } from '../../api/admin';
import { fmtDateTime } from '../../api/format';
import type { GateCheck } from '../../api/types';
import { GateLine } from '../../components/GateLine';
import { Badge, Button, Card, EmptyState, ErrorState, LiveRegion, Loading, type Announcement, type Tone } from '../../components/ui';
import {
  AI_LABELLED_LINE, MEASURES, gateCheckState, gateChecks, labelledByAi, percentText, scoreOf, targetState, type TargetState,
} from '../../features/accuracy/accuracy';
import { usePageTitle } from '../../hooks/usePageTitle';
import { POLL_MS } from './jobs/useJobs';

/** One key and one fetch; reads again every 5 s only while a score run is going on, as the jobs page does. */
const accuracyQuery = queryOptions({
  queryKey: ['admin-accuracy'],
  queryFn: () => adminApi.accuracy(),
  refetchInterval: (q) => (q.state.data?.running ? POLL_MS : false),
});

const isReport = (x: unknown): x is AccuracyReport => !!x && typeof x === 'object' && ('running' in x || 'latest' in x || 'gate' in x);

const TARGET_LOOK: Record<TargetState, { tone: Tone; text: string } | undefined> = {
  met: { tone: 'green', text: 'On target' },
  below: { tone: 'amber', text: 'Below target' },
  none: undefined,
};

/** Says when a score run starts and ends, never on each poll or on the first read. */
function useScoreAnnouncement(report?: AccuracyReport): Announcement | undefined {
  const was = useRef<boolean>();
  const [said, setSaid] = useState<Announcement>();
  useEffect(() => {
    if (!report) return;
    const running = !!report.running;
    const before = was.current;
    was.current = running;
    if (before === undefined || before === running) return;
    const text = running ? 'Scoring started.' : report.error ? `Scoring failed: ${report.error}` : 'Scoring finished. The scores below are new.';
    setSaid((a) => ({ id: (a?.id ?? 0) + 1, text }));
  }, [report]);
  return said;
}

/** The hand-check scores against their targets, per document, and the trust gate's checks. */
export function AdminAccuracyPage() {
  usePageTitle('Accuracy');
  const qc = useQueryClient();
  const q = useQuery(accuracyQuery);
  const score = useMutation({
    mutationFn: () => adminApi.scoreAccuracy(),
    onSuccess: (r) => { if (isReport(r)) qc.setQueryData(accuracyQuery.queryKey, (old) => ({ ...old, ...r })); },
    onSettled: () => qc.invalidateQueries({ queryKey: accuracyQuery.queryKey }),
  });
  const announcement = useScoreAnnouncement(q.data);
  if (q.isLoading) return <Loading label="Loading scores" />;
  if (!q.data) return <ErrorState error={q.error} />;
  const r = q.data;
  const running = !!r.running || score.isPending;
  return (
    <div className="stack">
      {q.error && <div className="banner" role="status">Couldn't refresh this page. It shows what it last read.</div>}
      <Card title="Hand-check scores"
            actions={<Button variant="primary" icon="refresh" aria-disabled={running || undefined} onClick={() => { if (!running) score.mutate(); }}>
              {running ? 'Scoring…' : 'Score now'}
            </Button>}>
        <div className="stack">
          {score.error && <p className="field-error" role="alert">{score.error instanceof Error ? score.error.message : "Couldn't start scoring."}</p>}
          {r.error && !running && <p className="field-error" role="alert">The last score run failed: {r.error}</p>}
          {labelledByAi(r) && <p className="callout">{AI_LABELLED_LINE}</p>}
          {r.latest ? <Scores run={r.latest} /> : (
            <EmptyState icon="list" title="No scores yet">Press Score now to score the register against the hand-checked set.</EmptyState>
          )}
          {r.goldenFiles != null && <p className="small muted">{r.goldenFiles === 1 ? '1 hand-checked document is loaded.' : `${r.goldenFiles} hand-checked documents are loaded.`}</p>}
        </div>
      </Card>
      {r.latest && r.latest.documents.length > 0 && <DocumentScores run={r.latest} />}
      <GateCard report={r} />
      <LiveRegion announcement={announcement} />
    </div>
  );
}

function Scores({ run }: { run: AccuracyRun }) {
  return (
    <>
      <p className="small muted">Scored {fmtDateTime(run.ranAt)}.</p>
      <div className="dt-scroll">
        <table className="plain-table">
          <caption className="sr-only">Hand-check scores against their targets</caption>
          <thead><tr><th scope="col">Measure</th><th scope="col" className="is-right">Score</th><th scope="col" className="is-right">Target</th><th scope="col">Against target</th></tr></thead>
          <tbody>
            {MEASURES.map((m) => {
              const s = scoreOf(run.overall, m.key);
              const look = TARGET_LOOK[targetState(s, m.target)];
              return (
                <tr key={m.key}>
                  <th scope="row">{m.label}<div className="cell-sub">{m.what}</div></th>
                  <td className="is-right">{percentText(s)}</td>
                  <td className="is-right">{m.target != null ? `${m.target}%` : <span className="muted">None set</span>}</td>
                  <td>{look ? <Badge tone={look.tone}>{look.text}</Badge> : <span className="muted">—</span>}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </>
  );
}

function DocumentScores({ run }: { run: AccuracyRun }) {
  return (
    <Card title="By document" padded={false}>
      <div className="dt-scroll">
        <table className="plain-table">
          <caption className="sr-only">Hand-check scores per document</caption>
          <thead>
            <tr>
              <th scope="col">Document</th>
              <th scope="col" className="is-right">Hand-checked duties</th>
              <th scope="col" className="is-right">Register duties</th>
              {MEASURES.map((m) => <th key={m.key} scope="col" className="is-right">{m.label}</th>)}
            </tr>
          </thead>
          <tbody>
            {run.documents.map((d) => (
              <tr key={d.code}>
                <th scope="row">
                  <Link to={`/admin/documents/${encodeURIComponent(d.code)}`}>{d.title ?? d.code}</Link>
                  {d.title && <span className="muted mono small"> {d.code}</span>}
                  {d.complete === false && <div className="cell-sub">Part of RBI's text could not be read for the hand-check.</div>}
                </th>
                <td className="is-right">{d.goldDuties ?? '—'}</td>
                <td className="is-right">{d.storedDuties ?? '—'}</td>
                {MEASURES.map((m) => <td key={m.key} className="is-right">{percentText(scoreOf(d.scores, m.key))}</td>)}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </Card>
  );
}

/** The documents a check names, each linked to where an editor settles it. */
function GateCodes({ check }: { check: GateCheck }) {
  const to = (code: string) => (check.key === 'documentsIncomplete'
    ? `/admin/documents/${encodeURIComponent(code)}/completeness` : `/admin/documents/${encodeURIComponent(code)}`);
  return (
    <p className="small gate-codes">
      <span className="muted">{check.key === 'documentsIncomplete' ? 'Settle them: ' : 'Documents: '}</span>
      {check.codes!.map((code, i) => <Fragment key={code}>{i > 0 && ', '}<Link to={to(code)} className="mono">{code}</Link></Fragment>)}
    </p>
  );
}

const CHECK_TONE = (c: GateCheck): Tone => (c.reportedOnly ? 'neutral' : c.met ? 'green' : 'amber');

function GateCard({ report }: { report: AccuracyReport }) {
  const checks = gateChecks(report);
  const gate = report.gate;
  return (
    <Card title="Trust gate">
      <div className="stack">
        <GateLine gate={gate} />
        {checks.length > 0 ? (
          <ul className="rows compact" aria-label="Trust gate checks">
            {checks.map((c) => (
              <li key={c.key} className="row">
                <div className="row-main">
                  <div className="row-title">{c.label}</div>
                  <div className="row-meta">
                    <span>Now: {c.value}</span>
                    {c.target && <span>Target: {c.target}</span>}
                  </div>
                  {c.codes && c.codes.length > 0 && <GateCodes check={c} />}
                </div>
                <Badge tone={CHECK_TONE(c)}>{gateCheckState(c)}</Badge>
              </li>
            ))}
          </ul>
        ) : gate && gate.reasons.length > 0 ? (
          <ul className="bullets">{gate.reasons.map((x) => <li key={x}>{x}</li>)}</ul>
        ) : !gate && <p className="muted">The server sent no trust gate figures.</p>}
      </div>
    </Card>
  );
}
