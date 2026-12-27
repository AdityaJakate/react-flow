import type { FlowStep } from '../../api/admin';
import { fmtDateTime, fmtFromNow } from '../../api/format';
import { Badge, Card, LinkButton } from '../../components/ui';
import { RUN_WORDS, isAiStep, isTimed, jobCardId, outcomeBadge, stepKind } from './howItWorks';

const CANT_RUN = "Can't run here";

/** One step of the flow, numbered, with when it runs, what goes in and what comes out. */
export function FlowStepCard({ step, n }: { step: FlowStep; n: number }) {
  const kind = stepKind(step);
  const outcome = outcomeBadge(step);
  const cls = ['flow-step', kind.person && 'is-person', isAiStep(step) && 'is-ai'].filter(Boolean).join(' ');
  // The list numbers the steps for screen readers; the number shown is for the eye.
  const title = <><span className="flow-num" aria-hidden>{n}</span> {step.name}</>;
  const badges = (
    <div className="badges">
      <Badge>{kind.label}</Badge>
      {outcome && <Badge tone={outcome.tone}>{outcome.text}</Badge>}
      {!step.available && <Badge tone="amber">{CANT_RUN}</Badge>}
    </div>
  );
  return (
    <li className={cls}>
      <Card title={title} level={3} actions={badges}>
        <p className="muted small">{step.what}</p>
        {!step.available && <p className="small">{CANT_RUN}.{step.unavailableReason ? ` ${step.unavailableReason}` : ''}</p>}
        <StepFacts step={step} />
        {step.jobId && (
          <div className="form-actions">
            <LinkButton size="sm" variant="ghost" iconRight="chevronRight" to={`/admin/jobs#${jobCardId(step.jobId)}`}>Open in Scheduled jobs</LinkButton>
          </div>
        )}
      </Card>
    </li>
  );
}

/**
 * Next run for timed steps only; Last run for any step the server has a run for. A timed step with no run yet has
 * no Last run line: its badge already says so.
 */
function StepFacts({ step }: { step: FlowStep }) {
  const run = step.lastRun;
  return (
    <dl className="facts">
      <dt>When</dt><dd>{step.when}</dd>
      {isTimed(step) && <>
        <dt>Next run</dt>
        <dd>{step.nextRunAt
          ? <><time dateTime={step.nextRunAt}>{fmtDateTime(step.nextRunAt)}</time> ({fmtFromNow(step.nextRunAt)})</>
          : step.kind === 'job' ? 'Only when someone presses Run now' : 'Not scheduled on this server'}</dd>
      </>}
      {run && <>
        <dt>Last run</dt>
        <dd><time dateTime={run.startedAt}>{fmtDateTime(run.startedAt)}</time> · {run.outcome ? RUN_WORDS[run.outcome] : 'Running'}</dd>
      </>}
      {step.inputs.length > 0 && <><dt>Goes in</dt><dd><Items items={step.inputs} /></dd></>}
      {step.outputs.length > 0 && <><dt>Comes out</dt><dd><Items items={step.outputs} /></dd></>}
    </dl>
  );
}

const Items = ({ items }: { items: string[] }) => <ul className="plain-list">{items.map((x) => <li key={x}>{x}</li>)}</ul>;
