import { useRef, useState, type FormEvent, type ReactNode } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { adminApi, type ReportView, type ReviewItem } from '../../api/admin';
import { fmtInstant, readableAddress } from '../../api/format';
import { DueLabel } from '../../components/DueLabel';
import { SourceTag } from '../../components/SourceTag';
import { whoItCoversLine } from '../../components/WhoItCovers';
import { Badge, Button, ErrorState, Loading, TextAreaField, TextButton, useAnnounce } from '../../components/ui';
import { bearerText } from '../dutyCard/dutyCard';
import { ReportStatusBadge, ReportStatusControl } from '../reports/ReportControls';
import { contactShown, hasProgress, typeText } from '../reports/reportsAdmin';
import { useReportChange } from '../reports/useReports';
import { aiCheckChip } from './verdicts';
import { CarveOutReview } from './CarveOutReview';
import { DependsOn } from '../definitions/DefinedTerm';
import { quoteRange, storedQuoteRange } from './checks';
import { CheckRow, MarkedText } from './ReviewChecks';
import { markLegend, parseRule, rbiTextHeading, reviewSourceTag, ruleText } from './review';
import { reviewKeys, useReviewMutation } from './useReviewMutation';

const FAILED = "Couldn't save. Try again.";
/** RBI's text isn't stored, so the sentence the duty rests on is marked inside the stored quote. */
const STORED_QUOTE_LEGEND = 'Highlighted: the sentence picked from this quote. Underlined: meaning words.';
const errorOf = (e: unknown) => (e instanceof ApiError && e.status === 400 ? e.message : e instanceof ApiError && e.status === 401 ? 'You were signed out. Sign in again.' : FAILED);

function Section({ title, children }: { title: string; children: ReactNode }) {
  return <section className="review-section"><h3 className="sub">{title}</h3>{children}</section>;
}

/** RBI's stored paragraphs beside what AI wrote from them. `aiLine`: the editable fields, in place of the read-only plain line. */
export function TextBeside({ item, aiLine }: { item: ReviewItem; aiLine?: ReactNode }) {
  const only = item.paragraphs.length === 1;
  const ranges = item.paragraphs.map((p) => quoteRange(item, p, only));
  // One highlight only: the first paragraph the quote is found in (the server lists the quoted one first).
  const first = ranges.findIndex(Boolean);
  const inQuote = storedQuoteRange(item);
  const checker = aiCheckChip(item.aiCheck);
  return (
    <div className="review-beside">
      <section className="review-pane">
        <div className="quote-head"><h3 className="sub">{rbiTextHeading(item.para)}</h3><SourceTag tag={{ kind: 'RBI_TEXT' }} /></div>
        {item.address && <p className="small">Clause: <strong>{readableAddress(item.address)}</strong></p>}
        {item.paragraphs.length > 0 && <p className="small muted">{markLegend(first >= 0)}</p>}
        {item.paragraphs.length > 0 ? item.paragraphs.map((p, i) => (
          <div key={`${p.chapter ?? ''}-${p.no}`} className="review-para">
            <p className="small muted">{p.chapter ? `${p.chapter} · ` : ''}{p.no === 'Intro' ? 'Preamble' : `Para ${p.no}`}</p>
            <MarkedText text={p.text} quote={i === first ? ranges[i] : undefined} terms={item.terms} />
          </div>
        )) : (
          <p className="muted">
            Not stored here.{' '}
            {item.documentSourceUrl
              ? <a href={item.documentSourceUrl} target="_blank" rel="noopener noreferrer">Read {item.para ? `para ${item.para}` : 'it'} on RBI's page<span className="sr-only"> (opens RBI's website)</span></a>
              : `Read ${item.para ? `para ${item.para}` : 'it'} on RBI's page.`}
          </p>
        )}
        <DependsOn terms={item.terms} />
        {item.bearer && <p className="row-meta small bearer-line"><Badge>Who must do it: {bearerText(item.bearer)}</Badge></p>}
      </section>
      <section className="review-pane">
        <div className="quote-head"><h3 className="sub">What AI wrote</h3><SourceTag tag={reviewSourceTag(item)} /></div>
        <CheckRow checks={item.checks} />
        {checker && <p className="ai-check"><Badge tone={checker.tone} pill className="badge-wrap">{checker.text}</Badge>
          {item.aiCheck?.reason && <span className="small muted"> {item.aiCheck.reason}</span>}</p>}
        {aiLine ?? (item.plain && <p>{item.plain}</p>)}
        {item.storedQuote && <>
          <p className="small muted">{item.quoteVerified ? "Quote, matched to RBI's text" : "Quote, not matched to RBI's text"}</p>
          {inQuote && <p className="small muted">{STORED_QUOTE_LEGEND}</p>}
          <blockquote>{inQuote ? <MarkedText text={item.storedQuote} quote={inQuote} /> : item.storedQuote}</blockquote>
        </>}
        {item.steps.length > 0 && <ol>{item.steps.map((s) => <li key={s}>{s}</li>)}</ol>}
        {!aiLine && <p className="review-due">{item.due ? <DueLabel rule={item.due} /> : item.dueText}</p>}
      </section>
    </div>
  );
}

const RULE_HELP = 'JSON, as on documents: {"attr": "entityType", "in": ["NBFC"]}, with "all", "any" or "not" to combine. Leave it empty for everyone the document covers.';

export function CoversSection({ item }: { item: ReviewItem }) {
  const [text, setText] = useState(() => ruleText(item.applicability ?? item.documentApplicability));
  const [invalid, setInvalid] = useState<string>();
  const box = useRef<HTMLTextAreaElement>(null);
  const save = useReviewMutation(item.code, (rule: unknown) => adminApi.setApplicability(item.code, rule));
  const fail = (message: string) => { setInvalid(message); box.current?.focus(); };
  const submit = (e: FormEvent) => {
    e.preventDefault();
    const parsed = parseRule(text);
    if (!parsed.ok) { fail(parsed.error); return; }
    setInvalid(undefined);
    // The server checks what the rule says; its words go beside the box.
    save.mutate(parsed.rule, { onError: (err) => { if (err instanceof ApiError && err.status === 400) fail(err.message); } });
  };
  const serverOther = save.isError && !(save.error instanceof ApiError && save.error.status === 400);
  return (
    <Section title="Who it covers">
      <p>{whoItCoversLine(item.applicabilityFrom)}</p>
      <CarveOutReview item={item} />
      <form className="stack" onSubmit={submit} noValidate>
        <TextAreaField ref={box} label="Rule" className="rule-field" rows={6} spellCheck={false} value={text} help={RULE_HELP} error={invalid}
                       onChange={(e) => { setText(e.target.value); setInvalid(undefined); }} />
        {serverOther && <p className="field-error" role="alert">{errorOf(save.error)}</p>}
        <div className="form-row">
          <Button type="submit" disabled={save.isPending}>{save.isPending ? 'Saving…' : 'Save who it covers'}</Button>
          <TextButton onClick={() => { setText(ruleText(item.documentApplicability)); setInvalid(undefined); }}>Use the document's rule</TextButton>
        </div>
      </form>
    </Section>
  );
}

/** The duty's reader reports, each with what the reader picked, its status and who sent it; editors set the status here too. */
export function ReportsSection({ item }: { item: ReviewItem }) {
  const q = useQuery({ queryKey: reviewKeys.reports(item.code), queryFn: () => adminApi.reportsFor(item.code) });
  const announce = useAnnounce();
  const change = useReportChange((r) => announce(hasProgress(r) ? 'Report status saved' : 'Report marked done'));
  return (
    <Section title="Reports">
      {q.isLoading ? <Loading /> : q.error ? <ErrorState error={q.error} /> : q.data!.length === 0 ? <p className="muted">No reports for this duty.</p> : (
        <ul className="rows compact">
          {q.data!.map((r) => (
            <li key={r.id} className="row">
              <div className="row-main">
                {typeText(r) && <p className="small"><strong>{typeText(r)}</strong></p>}
                <p className="report-message">{r.message}</p>
                <p className="small muted">{contactLine(r)} · Sent {fmtInstant(r.createdAt)}</p>
                {r.statusNote && <p className="small muted">Note to the reader: {r.statusNote}</p>}
              </div>
              <div className="row-side">
                {r.status === 'done' ? <Badge tone="green">Done</Badge> : hasProgress(r) && <ReportStatusBadge report={r} />}
                {r.status !== 'done' && (
                  <ReportStatusControl report={r} busy={change.isPending && change.variables?.report.id === r.id} title={item.title}
                                       onChange={(c, saved) => change.mutate(c, { onSuccess: saved })} />
                )}
              </div>
            </li>
          ))}
        </ul>
      )}
    </Section>
  );
}

/** "From a***@gmail.com" (masked on newer servers) or "No contact given". Reveal is on the Reports tab. */
const contactLine = (r: ReportView) => (contactShown(r) ? `From ${contactShown(r)}` : 'No contact given');
