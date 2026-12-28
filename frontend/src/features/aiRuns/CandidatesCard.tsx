import { useEffect, useRef, useState, type ReactNode } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi, type CandidateChange, type CandidateDuty, type CandidatesDiff } from '../../api/admin';
import { isSignedOut } from '../../api/errors';
import { fmtDateTime } from '../../api/format';
import { Button, Card, ErrorState, Loading, confirmToast, notify } from '../../components/ui';
import { reviewKeys } from '../review/useReviewMutation';
import { aiRunKeys, changeCount, diffCountsText, fieldLabel, isWaiting, notOnThisServer, promoteBody, promoteTitle } from './aiRuns';

type Action = 'promote' | 'discard';
const CARD_ID = 'shadow-run';
const BUSY_TEXT: Record<Action, string> = { promote: 'Promoting…', discard: 'Discarding…' };

/**
 * A shadow run's answers for the document, against the live register: what it would add, change and remove, with
 * Promote and Discard, each asked once more in a toast.
 */
export function CandidatesCard({ code }: { code: string }) {
  const q = useQuery({ queryKey: aiRunKeys.candidates(code), queryFn: () => adminApi.candidates(code), retry: false });
  const act = useCandidateAction(code);
  const diff = q.data;
  const waiting = isWaiting(diff);
  return (
    <Card title="Shadow run" id={CARD_ID}
          actions={waiting && diff && <>
            <Button variant="danger" icon="trash" aria-disabled={!!act.busy || undefined} onClick={() => act.start('discard', diff)}>
              {act.busy === 'discard' ? BUSY_TEXT.discard : 'Discard'}</Button>
            <Button variant="primary" icon="check" aria-disabled={!!act.busy || undefined} onClick={() => act.start('promote', diff)}>
              {act.busy === 'promote' ? BUSY_TEXT.promote : 'Promote'}</Button>
          </>}>
      {q.isLoading ? <Loading label="Loading the shadow run" />
        : q.error ? (notOnThisServer(q.error) ? <p className="muted">This server doesn't keep shadow runs yet.</p> : <ErrorState error={q.error} />)
        : !waiting ? <p className="muted">No shadow run is waiting for this document. A shadow run's answers show here before they reach the register.</p>
        : <Diff diff={diff!} />}
    </Card>
  );
}

function Diff({ diff }: { diff: CandidatesDiff }) {
  const about = [diff.ranAt && `Run ${fmtDateTime(diff.ranAt)}`, diff.model, diff.promptVersion && `prompt version ${diff.promptVersion}`].filter(Boolean).join(' · ');
  return (
    <div className="stack">
      <p className="small muted">
        {about ? `${about}. ` : ''}Against the live register: {changeCount(diff) > 0 ? diffCountsText(diff) : 'no duty differs'}.
        {' '}Nothing reaches readers until you promote it. Promoting also replaces the summary, what changed and the penalty notes.
      </p>
      {diff.added.length > 0 && <Group title="Added" count={diff.added.length}>{diff.added.map((d, i) => <DutyRow key={d.code ?? `a${i}`} duty={d} />)}</Group>}
      {diff.changed.length > 0 && <Group title="Changed" count={diff.changed.length}>{diff.changed.map((c) => <ChangeRow key={c.code} change={c} />)}</Group>}
      {diff.removed.length > 0 && <Group title="Removed" count={diff.removed.length}>{diff.removed.map((d, i) => <DutyRow key={d.code ?? `r${i}`} duty={d} />)}</Group>}
    </div>
  );
}

function Group({ title, count, children }: { title: string; count: number; children: ReactNode }) {
  return (
    <section className="candidate-group" aria-label={`${title}, ${count}`}>
      <h3 className="sub">{title} <span className="count">{count}</span></h3>
      <ul className="rows compact">{children}</ul>
    </section>
  );
}

const where = (d: CandidateDuty) => d.address ?? (d.para ? `Para ${d.para}` : undefined);

function DutyRow({ duty }: { duty: CandidateDuty }) {
  return (
    <li className="row">
      <div className="row-main">
        <div className="row-title">{duty.title}</div>
        <div className="row-meta">{duty.code && <span className="mono">{duty.code}</span>}{where(duty) && <span>{where(duty)}</span>}{duty.dueText && <span>{duty.dueText}</span>}</div>
        {duty.plain && <p className="small">{duty.plain}</p>}
      </div>
    </li>
  );
}

function ChangeRow({ change }: { change: CandidateChange }) {
  const fields = Object.entries(change.fields ?? {});
  return (
    <li className="row">
      <div className="row-main">
        <div className="row-title">{change.candidate.title}</div>
        <div className="row-meta"><span className="mono">{change.code}</span>{where(change.candidate) && <span>{where(change.candidate)}</span>}</div>
        {fields.length > 0 ? (
          <dl className="facts">
            {fields.map(([key, f]) => (
              <div key={key} className="facts-row">
                <dt>{fieldLabel(key)}</dt>
                <dd><span className="field-change muted">Now: {f.old || '(empty)'}</span><span className="field-change">Shadow: {f.new || '(empty)'}</span></dd>
              </div>
            ))}
          </dl>
        ) : change.candidate.plain && <p className="small">{change.candidate.plain}</p>}
      </div>
    </li>
  );
}

/** Asks, then promotes or discards; says how it went in a toast. The question closes, as a no, if the page goes away. */
function useCandidateAction(code: string) {
  const qc = useQueryClient();
  const [busy, setBusy] = useState<Action>();
  const working = useRef(false);
  const leaving = useRef<AbortController>();
  useEffect(() => {
    const c = new AbortController();
    leaving.current = c;
    return () => c.abort();
  }, []);

  const start = async (action: Action, diff: CandidatesDiff) => {
    const signal = leaving.current?.signal;
    if (working.current || !signal || signal.aborted) return;
    working.current = true;
    try {
      const ok = await confirmToast(action === 'promote'
        ? { title: promoteTitle(diff), body: <p>{promoteBody(diff)}</p>, confirmLabel: 'Promote', signal }
        : { title: "Discard this shadow run's answers?", body: <p>The register stays as it is. This can't be undone.</p>, confirmLabel: 'Discard', danger: true, signal });
      if (!ok || signal.aborted) return;
      setBusy(action);
      try {
        await (action === 'promote' ? adminApi.promoteCandidates(code) : adminApi.discardCandidates(code));
      } catch (e) {
        if (isSignedOut(e)) qc.invalidateQueries({ queryKey: ['me'] });
        notify.error(action === 'promote' ? "Couldn't promote the shadow run." : "Couldn't discard the shadow run.", e instanceof Error ? e.message : undefined);
        return;
      } finally {
        setBusy(undefined);
      }
      notify.success(action === 'promote' ? 'Promoted to the register.' : 'Shadow run discarded.');
      // The buttons go away with the run, so focus goes to the card rather than to the page's start.
      document.getElementById(CARD_ID)?.focus();
      await Promise.all([
        qc.invalidateQueries({ queryKey: aiRunKeys.candidates(code) }),
        qc.invalidateQueries({ queryKey: aiRunKeys.runs(code) }),
        ...(action === 'promote' ? [
          qc.invalidateQueries({ queryKey: ['doc', code] }),
          qc.invalidateQueries({ queryKey: ['admin-doc', code] }),
          qc.invalidateQueries({ queryKey: ['view'] }),
          qc.invalidateQueries({ queryKey: ['changes'] }),
          qc.invalidateQueries({ queryKey: reviewKeys.queue }),
          qc.invalidateQueries({ queryKey: ['review-item'] }),
        ] : []),
      ]);
    } finally {
      working.current = false;
    }
  };
  return { busy, start };
}
