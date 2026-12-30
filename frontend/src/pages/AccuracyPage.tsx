import { useQuery } from '@tanstack/react-query';
import { ApiError, api } from '../api/client';
import type { GateCheck, PublicAccuracy } from '../api/types';
import { SITE_INDEPENDENCE } from '../components/IndependenceLine';
import { DUTY_FOOT_TEXT, SourceTag } from '../components/SourceTag';
import { Card, EmptyState, ErrorState, Icon, Loading, PageHeader, StatCard } from '../components/ui';
import { AI_LABELLED_LINE, percentText } from '../features/accuracy/accuracy';
import {
  AUDIT_LABEL, CLAUSE_HEADLINE, HEADLINES, LABEL_ROWS, auditHint, checkSentence, completeOnlyText, linesText, measuredOnText, publicChecks, reportsLine, targetHint,
} from '../features/accuracy/publicAccuracy';
import { usePageTitle } from '../hooks/usePageTitle';

export const ACCURACY_TITLE = 'How accurate is RBI Simplify?';
export const EMAIL_WAITS_LINE = 'The email waits until every check is green.';

/** The public accuracy and trust page (design: Accuracy artboard). Figures only; nothing about any person. */
export function AccuracyPage() {
  usePageTitle('Accuracy');
  const q = useQuery({ queryKey: ['public-accuracy'], queryFn: api.accuracy, staleTime: 600_000, retry: false });
  if (q.isLoading) return <Loading label="Loading the figures" />;
  const older = q.error instanceof ApiError && q.error.status === 404;
  if (q.error && !older) return <><PageHeader title={ACCURACY_TITLE} /><ErrorState error={q.error} /></>;
  const a = q.data;
  const on = measuredOnText(a);
  return (
    <div className="stack accuracy-page">
      <PageHeader title={ACCURACY_TITLE}
                  subtitle={`${on ? `Measured on ${on}` : 'Measured'} against hand-checked documents and a blind audit of editor-accepted lines.`} />
      {!a ? (
        <Card>
          <EmptyState icon="list" title="These figures aren't published yet">This server doesn't publish its accuracy figures yet.</EmptyState>
          <IndependenceNote />
        </Card>
      ) : <Figures a={a} />}
    </div>
  );
}

/** The independence line, as the design ends the page. */
export const INDEPENDENCE_NOTE = `${SITE_INDEPENDENCE} ${DUTY_FOOT_TEXT}`;
function IndependenceNote() {
  return <p className="small muted">{INDEPENDENCE_NOTE}</p>;
}

function Figures({ a }: { a: PublicAccuracy }) {
  const overall = a.latest?.overall;
  const complete = a.latest?.completeOnly;
  const audit = a.auditErrorRate30d;
  const clause = overall?.clauseAccuracy;
  return (
    <>
      {a.labelledByAi && <p className="callout" role="note">{AI_LABELLED_LINE}</p>}
      <section aria-label="Scores against targets" className="stats accuracy-stats">
        {HEADLINES.map((h) => (
          <StatCard key={h.key} label={h.label} value={percentText(overall?.[h.key])} hint={targetHint(h.target)} more={completeOnlyText(complete, h.key)} />
        ))}
        {clause != null && (
          <StatCard label={CLAUSE_HEADLINE.label} value={percentText(clause)} hint={CLAUSE_HEADLINE.hint} more={completeOnlyText(complete, CLAUSE_HEADLINE.key)} />
        )}
        <StatCard label={AUDIT_LABEL} value={audit == null ? 'None audited' : percentText(audit)} hint={auditHint()} more="Last 30 days" />
      </section>
      <div className="accuracy-split">
        <LinesByLabel a={a} />
        <EmailChecks checks={publicChecks(a)} />
      </div>
      <Card title="Reader reports this month">
        <p>{reportsLine(a.reportsThisMonth) ?? 'Not counted yet.'}</p>
        <IndependenceNote />
      </Card>
    </>
  );
}

function LinesByLabel({ a }: { a: PublicAccuracy }) {
  return (
    <Card title="Lines by label" padded={false} className="accuracy-labels">
      <div className="dt-scroll">
        <table className="plain-table">
          <caption className="sr-only">Lines in the register by label, and where each can go</caption>
          <thead><tr><th scope="col">Label</th><th scope="col" className="is-right">Lines</th><th scope="col">Where it can go</th></tr></thead>
          <tbody>
            {LABEL_ROWS.map((r) => (
              <tr key={r.kind}>
                <th scope="row"><SourceTag tag={{ kind: r.kind }} /></th>
                <td className="is-right">{linesText(a.linesByLabel?.[r.kind])}</td>
                <td>{r.where}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </Card>
  );
}

const LOOK = (c: GateCheck) => (c.reportedOnly ? 'amber' : c.met ? 'green' : 'red');

/** The weekly email's checks: green when met, red when not, amber when only reported. The words say which too. */
function EmailChecks({ checks }: { checks: GateCheck[] }) {
  return (
    <Card title="Weekly email checks" className="accuracy-checks">
      {checks.length === 0 ? <p className="muted">The server sent no checks.</p> : (
        <ul className="email-checks" aria-label="Weekly email checks">
          {checks.map((c) => (
            <li key={c.key} className={`email-check email-check-${LOOK(c)}`}>
              <Icon name={c.met ? 'checkCircle' : c.reportedOnly ? 'help' : 'x'} size={14} />
              <span><span className="sr-only">{c.reportedOnly ? 'Reported only: ' : c.met ? 'Met: ' : 'Not met: '}</span>{checkSentence(c)}</span>
            </li>
          ))}
        </ul>
      )}
      <p className="small muted">{EMAIL_WAITS_LINE}</p>
    </Card>
  );
}
