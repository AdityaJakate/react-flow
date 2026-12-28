import { useRef, useState, type FormEvent, type ReactNode } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { adminApi, type ReviewItem } from '../../api/admin';
import { fmtInstant } from '../../api/format';
import type { DutyFunction, DutyType } from '../../api/types';
import { DueLabel } from '../../components/DueLabel';
import { DUTY_FUNCTIONS, DUTY_TYPES, dutyTypeLabel, functionOptionLabel } from '../../components/DutyBadges';
import { SourceTag } from '../../components/SourceTag';
import { whoItCoversLine } from '../../components/WhoItCovers';
import { Badge, Button, CheckChips, ErrorState, Loading, TextAreaField, TextButton } from '../../components/ui';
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

/** RBI's stored paragraphs beside what AI wrote from them. */
export function TextBeside({ item }: { item: ReviewItem }) {
  const only = item.paragraphs.length === 1;
  const ranges = item.paragraphs.map((p) => quoteRange(item, p, only));
  // One highlight only: the first paragraph the quote is found in (the server lists the quoted one first).
  const first = ranges.findIndex(Boolean);
  const inQuote = storedQuoteRange(item);
  return (
    <div className="review-beside">
      <section className="review-pane">
        <div className="quote-head"><h3 className="sub">{rbiTextHeading(item.para)}</h3><SourceTag tag={{ kind: 'RBI_TEXT' }} /></div>
        {item.address && <p className="small">Clause: <strong>{item.address}</strong></p>}
        {item.paragraphs.length > 0 && <p className="small muted">{markLegend(first >= 0)}</p>}
        {item.paragraphs.length > 0 ? item.paragraphs.map((p, i) => (
          <div key={`${p.chapter ?? ''}-${p.no}`} className="review-para">
            <p className="small muted">{p.chapter ? `${p.chapter} · ` : ''}{p.no === 'Intro' ? 'Preamble' : `Para ${p.no}`}</p>
            <MarkedText text={p.text} quote={i === first ? ranges[i] : undefined} />
          </div>
        )) : (
          <p className="muted">
            Not stored here.{' '}
            {item.documentSourceUrl
              ? <a href={item.documentSourceUrl} target="_blank" rel="noopener noreferrer">Read {item.para ? `para ${item.para}` : 'it'} on RBI's page<span className="sr-only"> (opens RBI's website)</span></a>
              : `Read ${item.para ? `para ${item.para}` : 'it'} on RBI's page.`}
          </p>
        )}
      </section>
      <section className="review-pane">
        <div className="quote-head"><h3 className="sub">What AI wrote</h3><SourceTag tag={reviewSourceTag(item)} /></div>
        <CheckRow checks={item.checks} />
        {item.plain && <p>{item.plain}</p>}
        {item.storedQuote && <>
          <p className="small muted">{item.quoteVerified ? "Quote, matched to RBI's text" : "Quote, not matched to RBI's text"}</p>
          {inQuote && <p className="small muted">{STORED_QUOTE_LEGEND}</p>}
          <blockquote>{inQuote ? <MarkedText text={item.storedQuote} quote={inQuote} /> : item.storedQuote}</blockquote>
        </>}
        {item.steps.length > 0 && <ol>{item.steps.map((s) => <li key={s}>{s}</li>)}</ol>}
        <p className="review-due">{item.due ? <DueLabel rule={item.due} /> : item.dueText}</p>
      </section>
    </div>
  );
}

export function ClassificationSection({ item }: { item: ReviewItem }) {
  const [type, setType] = useState<DutyType>(item.dutyType ?? 'process');
  const [who, setWho] = useState<string[]>(item.functions);
  const save = useReviewMutation(item.code, () => adminApi.classify(item.code, type, who as DutyFunction[]));
  return (
    <Section title="Duty type and who">
      <div className="stack">
        <label className="field"><span className="field-label">Duty type</span>
          <select value={type} onChange={(e) => setType(e.target.value as DutyType)}>
            {DUTY_TYPES.map((t) => <option key={t} value={t}>{dutyTypeLabel(t)}</option>)}
          </select>
        </label>
        <CheckChips legend="Who does it" options={DUTY_FUNCTIONS.map((f) => ({ value: f, label: functionOptionLabel(f) }))} value={who} onChange={setWho} />
        {save.isError && <p className="field-error" role="alert">{errorOf(save.error)}</p>}
        <div><Button onClick={() => save.mutate(undefined)} disabled={save.isPending}>{save.isPending ? 'Saving…' : 'Save duty type and who'}</Button></div>
      </div>
    </Section>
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
      <form className="stack" onSubmit={submit} noValidate>
        <p>{whoItCoversLine(item.applicabilityFrom)}</p>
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

export function ReportsSection({ item }: { item: ReviewItem }) {
  const q = useQuery({ queryKey: reviewKeys.reports(item.code), queryFn: () => adminApi.reportsFor(item.code) });
  const done = useReviewMutation(item.code, (id: number) => adminApi.setReportStatus(id, 'done'), 'Report marked done');
  return (
    <Section title="Reports">
      {q.isLoading ? <Loading /> : q.error ? <ErrorState error={q.error} /> : q.data!.length === 0 ? <p className="muted">No reports for this duty.</p> : (
        <ul className="rows compact">
          {q.data!.map((r) => (
            <li key={r.id} className="row">
              <div className="row-main">
                <p className="report-message">{r.message}</p>
                <p className="small muted">{r.contact ? `From ${r.contact}` : 'No contact given'} · Sent {fmtInstant(r.createdAt)}</p>
              </div>
              {r.status === 'done' ? <Badge tone="green">Done</Badge>
                : <Button size="sm" onClick={() => done.mutate(r.id)} disabled={done.isPending}>Mark done</Button>}
            </li>
          ))}
        </ul>
      )}
      {done.isError && <p className="field-error" role="alert">{errorOf(done.error)}</p>}
    </Section>
  );
}
