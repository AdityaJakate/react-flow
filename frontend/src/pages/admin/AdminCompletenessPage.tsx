import { readableAddress, whereCited, whereCitedTitle } from '../../api/format';
import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { adminApi, type DutySentence, type ReviewItem } from '../../api/admin';
import type { DutyType, SourceTag as SourceTagT } from '../../api/types';
import { DUTY_TYPES, dutyTypeLabel } from '../../components/DutyBadges';
import { SourceTag } from '../../components/SourceTag';
import {
  Badge, Button, Card, EmptyState, ErrorState, Loading, SelectField, StatCard, TextAreaField, TextField, notify,
} from '../../components/ui';
import { AiRunsCard } from '../../features/aiRuns/AiRunsCard';
import {
  BATCH_FOOT, BATCH_LINE, NO_DUTY_REASONS, completeness, dutyWordPieces, labelCounts, missedOf, othersOf, sentencesOf,
} from '../../features/completeness/completeness';
import { PENDING_BEARER, bearerText, isOthersDuty } from '../../features/dutyCard/dutyCard';
import { reviewSourceTag } from '../../features/review/review';
import { reviewKeys } from '../../features/review/useReviewMutation';
import { refreshAfterVerdict, verdictError } from '../../features/review/useVerdict';
import { usePageTitle } from '../../hooks/usePageTitle';

const OLDER = (what: string) => `This server doesn't ${what} yet.`;
const isOlder = (e: unknown) => e instanceof ApiError && (e.status === 404 || e.status === 405);
const DOC_SIZE = 100;

/**
 * One document's completeness and sign-off: whether every sentence with duty words in RBI's text has a duty or a reason,
 * its lines by label, the blind audit waiting, the possible missed duties to decide, the duties that aren't the entity's,
 * batch accept for clean lines, and the AI runs.
 */
export function AdminCompletenessPage() {
  const { code = '' } = useParams();
  const doc = useQuery({ queryKey: ['admin-doc', code], queryFn: () => adminApi.document(code) });
  usePageTitle(doc.data ? `Completeness: ${doc.data.shortTitle ?? doc.data.title}` : 'Completeness');
  // Document mode lists every live duty of the document, to check or checked, with the progress count.
  const lines = useQuery({
    queryKey: [...reviewKeys.queue, { document: code, mode: 'document', size: DOC_SIZE }],
    queryFn: () => adminApi.reviewQueue({ document: code, mode: 'document', size: DOC_SIZE }),
  });
  const sentences = useQuery({ queryKey: reviewKeys.sentences(code), queryFn: () => adminApi.dutySentences(code), retry: false });
  const audits = useQuery({ queryKey: reviewKeys.auditQueue, queryFn: () => adminApi.auditQueue(0, 100), retry: false });

  if (doc.isLoading) return <Loading />;
  if (doc.error) return <ErrorState error={doc.error} />;
  const items = lines.data?.items ?? [];
  // Every live duty of the document listed, to check or checked: what a sentence can be covered by.
  const duties = items.filter((x) => !x.retiredAt);
  // Not every live duty is listed: past the first page.
  const dutiesCut = (lines.data?.total ?? 0) > items.length;
  const all = sentencesOf(sentences.data);
  const missed = missedOf(all);
  const banner = sentences.data ? completeness(sentences.data) : undefined;
  const counts = labelCounts(items, lines.data?.progress);
  const auditWaiting = audits.data?.items.filter((a) => a.duty.documentCode === code).length;
  const others = [...othersOf(all).map((s) => ({ key: `s-${s.id}`, where: readableAddress(s.address), text: s.sentence, bearer: s.bearer, code: undefined as string | undefined, tag: undefined as SourceTagT | undefined })),
    ...duties.filter((x) => isOthersDuty(x.bearer)).map((x) => ({ key: `o-${x.code}`, where: whereCitedTitle(x.address, x.para), text: x.title, bearer: x.bearer, code: x.code,
      tag: reviewSourceTag(x) }))];

  return (
    <div className="stack completeness">
      <div>
        <p className="small muted"><Link to="/admin">Documents</Link> · <Link to={`/admin/documents/${encodeURIComponent(code)}`}>Edit</Link> ·{' '}
          <Link to={`/admin/review?document=${encodeURIComponent(code)}`}>Review this document's lines</Link></p>
        <h2 className="review-title">{doc.data!.title}</h2>
      </div>

      {sentences.isLoading ? <Loading label="Reading the duty sentences" /> : isOlder(sentences.error)
        ? <p className="muted">{OLDER('scan for missed duties')}</p>
        : sentences.error ? <ErrorState error={sentences.error} /> : banner && (
          <div className={`callout ${banner.complete ? 'callout-green' : 'callout-amber'} completeness-banner`} role="status">
            <div><strong>{banner.title}</strong><p className="callout-text small">{banner.line}</p></div>
            {missed.length > 0 && <a href="#missed">Go to {missed.length.toLocaleString('en-IN')} possible missed {missed.length === 1 ? 'duty' : 'duties'}</a>}
          </div>
        )}

      {lines.isLoading ? <Loading label="Counting lines" /> : lines.error ? <ErrorState error={lines.error} /> : (
        <div className="stats">
          <StatCard label="Checked by an editor" value={counts.checked.toLocaleString('en-IN')} hint={`of ${counts.total.toLocaleString('en-IN')} duties`} tone="green" />
          <StatCard label="Passed automatic checks" value={counts.autoChecked.toLocaleString('en-IN')} hint={counts.partial ? `not read by a person (first ${DOC_SIZE} lines)` : 'not read by a person'} />
          <StatCard label="AI draft, not checked" value={counts.aiDraft.toLocaleString('en-IN')} hint="kept out of exports" tone="amber" />
          <StatCard label="Spot check" value={auditWaiting === undefined ? '–' : `${auditWaiting.toLocaleString('en-IN')} waiting`}
                    hint={counts.secondCheck ? `blind audit · ${counts.secondCheck} second checks pending` : 'blind audit of accepted lines'} to="/admin/checks?tab=audit" />
        </div>
      )}

      <div className="completeness-layout">
        <Card title="Possible missed duties" id="missed" padded={false}>
          <p className="card-body small muted">RBI sentences with shall, should or must that no duty cites.</p>
          {sentences.isLoading ? null : sentences.error ? <div className="card-body"><p className="muted">{isOlder(sentences.error) ? OLDER('scan for missed duties') : "Couldn't load them."}</p></div>
            : missed.length === 0 ? <EmptyState icon="check" title="No possible missed duties." />
            : <ul className="rows">{missed.map((s) => <MissedSentence key={s.id} code={code} s={s} duties={duties} dutiesCut={dutiesCut} />)}</ul>}
        </Card>
        <div className="stack">
          <BatchAccept code={code} items={items} />
          {others.length > 0 && (
            <Card title="Not the entity's duty">
              <p className="small muted">Who must do these is not the entity, so they stay out of the register and never count as missed.
                A duty whose new bearer waits for a second check stays in the register until it passes. Open a duty to change who must do it.</p>
              <ul className="rows compact">
                {others.map((o) => (
                  <li key={o.key} className="row"><div className="row-main">
                    {o.where && <p className="small muted">{o.where}</p>}
                    <p>{o.code ? <Link to={`/admin/review?ob=${encodeURIComponent(o.code)}`}>{o.text}</Link> : o.text}</p>
                    <p className="small row-meta"><Badge>Who must do it: {bearerText(o.bearer)}</Badge>
                      {o.tag?.kind === 'SECOND_CHECK_PENDING' && <SourceTag tag={o.tag} />}</p>
                    {o.tag?.kind === 'SECOND_CHECK_PENDING' && <p className="small muted">{PENDING_BEARER}</p>}
                  </div></li>
                ))}
              </ul>
            </Card>
          )}
          <AiRunsCard code={code} />
        </div>
      </div>
    </div>
  );
}

type Choice = 'add' | 'covered' | 'no_duty';

/** One sentence with duty words that no duty cites, with the three ways to settle it. */
function MissedSentence({ code, s, duties, dutiesCut }: { code: string; s: DutySentence; duties: ReviewItem[]; dutiesCut: boolean }) {
  const [choice, setChoice] = useState<Choice>();
  const qc = useQueryClient();
  const settle = useMutation({
    mutationFn: async (c: { kind: Choice; title?: string; dueText?: string; dutyType?: DutyType; obligationCode?: string; reasonCode?: string; note?: string }) => {
      if (c.kind === 'add') {
        // One step: the server adds the duty through the review record, citing the sentence's own paragraph and quoting
        // the sentence word for word, and settles the sentence with it. Nothing is left half done if it fails.
        const settled = await adminApi.setDisposition(code, s.id, { disposition: 'added', title: c.title, dueText: c.dueText, dutyType: c.dutyType });
        return settled.obligationCode ? `Added as ${settled.obligationCode}.` : 'Added as a duty.';
      }
      if (c.kind === 'covered') {
        await adminApi.setDisposition(code, s.id, { disposition: 'covered', obligationCode: c.obligationCode });
        return 'Marked as covered.';
      }
      await adminApi.setDisposition(code, s.id, { disposition: 'no_duty', reasonCode: c.reasonCode, ...(c.note ? { note: c.note } : {}) });
      return 'Marked as no duty.';
    },
    onSuccess: async (message) => {
      setChoice(undefined);
      notify.success(message);
      await refreshAfterVerdict(qc, [], code);
      // The sentence leaves the list, so the keyboard goes to the list's card rather than the page's top.
      document.getElementById('missed')?.focus();
    },
  });
  const cancel = () => setChoice(undefined);
  return (
    <li className="row missed-sentence">
      <div className="row-main stack">
        {s.address && <p className="small muted">{readableAddress(s.address)}</p>}
        <p>{dutyWordPieces(s.sentence).map((p, i) => (p.duty ? <strong key={i}>{p.text}</strong> : <span key={i}>{p.text}</span>))}</p>
        {settle.isError && <p className="field-error" role="alert">{verdictError(settle.error)}</p>}
        {!choice && (
          <div className="form-row">
            <Button size="sm" variant="primary" onClick={() => setChoice('add')}>Add as a duty</Button>
            <Button size="sm" onClick={() => setChoice('covered')}>Covered by another duty</Button>
            <Button size="sm" onClick={() => setChoice('no_duty')}>No duty: give a reason</Button>
          </div>
        )}
        {choice === 'add' && <AddForm busy={settle.isPending} onCancel={cancel} onSave={(d) => settle.mutate({ kind: 'add', ...d })} />}
        {choice === 'covered' && <CoveredForm duties={duties} cut={dutiesCut} busy={settle.isPending} onCancel={cancel} onSave={(obligationCode) => settle.mutate({ kind: 'covered', obligationCode })} />}
        {choice === 'no_duty' && <NoDutyForm busy={settle.isPending} onCancel={cancel} onSave={(reasonCode, note) => settle.mutate({ kind: 'no_duty', reasonCode, note })} />}
      </div>
    </li>
  );
}

function useFocusFirst<T extends HTMLElement>() {
  const ref = useRef<T>(null);
  useEffect(() => ref.current?.focus(), []);
  return ref;
}

function AddForm({ busy, onCancel, onSave }: { busy: boolean; onCancel: () => void; onSave: (d: { title: string; dueText?: string; dutyType: DutyType }) => void }) {
  const first = useFocusFirst<HTMLInputElement>();
  const [title, setTitle] = useState('');
  const [dueText, setDueText] = useState('');
  const [dutyType, setDutyType] = useState<DutyType>('process');
  const [error, setError] = useState<string>();
  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (!title.trim()) { setError('Write what the entity must do.'); first.current?.focus(); return; }
    onSave({ title: title.trim(), dueText: dueText.trim() || undefined, dutyType });
  };
  return (
    <form className="stack" onSubmit={submit} noValidate>
      <p className="small muted">This sentence becomes the duty's exact quote. The duty is yours, written by an editor.</p>
      <div className="ai-line-grid">
        <TextField ref={first} label="Must do" value={title} error={error} onChange={(e) => { setTitle(e.target.value); setError(undefined); }} />
        <TextField label="By when" value={dueText} onChange={(e) => setDueText(e.target.value)} />
        <SelectField label="Duty type" value={dutyType} onChange={(e) => setDutyType(e.target.value as DutyType)}>
          {DUTY_TYPES.map((t) => <option key={t} value={t}>{dutyTypeLabel(t)}</option>)}
        </SelectField>
      </div>
      <div className="form-row">
        <Button size="sm" variant="primary" type="submit" disabled={busy}>Add the duty</Button>
        <Button size="sm" variant="ghost" onClick={onCancel}>Cancel</Button>
      </div>
    </form>
  );
}

function CoveredForm({ duties, cut, busy, onCancel, onSave }:
  { duties: ReviewItem[]; cut: boolean; busy: boolean; onCancel: () => void; onSave: (code: string) => void }) {
  const first = useFocusFirst<HTMLSelectElement>();
  const [picked, setPicked] = useState('');
  const [error, setError] = useState<string>();
  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (!picked) { setError('Pick the duty that covers this sentence.'); first.current?.focus(); return; }
    onSave(picked);
  };
  return (
    <form className="stack" onSubmit={submit} noValidate>
      <SelectField ref={first} label="Covered by" value={picked} error={error} onChange={(e) => { setPicked(e.target.value); setError(undefined); }}>
        <option value="">Pick a duty of this document</option>
        {duties.map((d) => <option key={d.code} value={d.code}>{d.title}{whereCited(d.address, d.para) ? ` (${whereCited(d.address, d.para)})` : ''}</option>)}
      </SelectField>
      {duties.length === 0 && <p className="small muted">This document has no duties to pick yet. Add this sentence as a duty instead.</p>}
      {cut && <p className="small muted">Not every duty of this document is listed: at most the first {DOC_SIZE} to check and the first {DOC_SIZE} checked.</p>}
      <div className="form-row">
        <Button size="sm" variant="primary" type="submit" disabled={busy || duties.length === 0}>Mark as covered</Button>
        <Button size="sm" variant="ghost" onClick={onCancel}>Cancel</Button>
      </div>
    </form>
  );
}

function NoDutyForm({ busy, onCancel, onSave }: { busy: boolean; onCancel: () => void; onSave: (reasonCode: string, note?: string) => void }) {
  const first = useFocusFirst<HTMLSelectElement>();
  const [reason, setReason] = useState('');
  const [note, setNote] = useState('');
  const [errors, setErrors] = useState<{ reason?: string; note?: string }>({});
  const submit = (e: FormEvent) => {
    e.preventDefault();
    const found = { reason: reason ? undefined : 'Pick a reason.', note: reason === 'other' && !note.trim() ? 'Say why in the note: the reason is Other.' : undefined };
    setErrors(found);
    if (found.reason) { first.current?.focus(); return; }
    if (found.note) return;
    onSave(reason, note.trim() || undefined);
  };
  return (
    <form className="stack" onSubmit={submit} noValidate>
      <SelectField ref={first} label="Why it sets no duty" value={reason} error={errors.reason} onChange={(e) => { setReason(e.target.value); setErrors({}); }}>
        <option value="">Pick a reason</option>
        {NO_DUTY_REASONS.map((r) => <option key={r.code} value={r.code}>{r.label}</option>)}
      </SelectField>
      <TextAreaField label={reason === 'other' ? 'Note (needed: say why)' : 'Note (optional)'} rows={2} value={note} error={errors.note}
                     onChange={(e) => { setNote(e.target.value); setErrors({}); }} />
      <div className="form-row">
        <Button size="sm" variant="primary" type="submit" disabled={busy}>Save the reason</Button>
        <Button size="sm" variant="ghost" onClick={onCancel}>Cancel</Button>
      </div>
    </form>
  );
}

/** Up to ten clean lines (passed every check, not high-risk) accepted at once; one in five goes to a blind audit. */
function BatchAccept({ code, items }: { code: string; items: ReviewItem[] }) {
  const qc = useQueryClient();
  const q = useQuery({ queryKey: reviewKeys.batch(code), queryFn: () => adminApi.batchAcceptable(code), retry: false });
  const [picked, setPicked] = useState<string[]>([]);
  const accept = useMutation({
    mutationFn: () => adminApi.batchAccept(code, picked),
    onSuccess: async (r) => {
      notify.success(r.message ?? `${r.accepted.length} lines accepted.`);
      setPicked([]);
      await refreshAfterVerdict(qc, r.accepted, code);
      // The accepted lines leave the list; the keyboard stays on this card.
      document.getElementById('batch-accept')?.focus();
    },
  });
  if (q.isLoading) return <Card title="Accept clean lines together"><Loading /></Card>;
  if (q.error) return <Card title="Accept clean lines together">{isOlder(q.error) ? <p className="muted">{OLDER('batch accept')}</p> : <ErrorState error={q.error} />}</Card>;
  const b = q.data!;
  const title = (c: string) => items.find((x) => x.code === c);
  const max = b.max || 10;
  const toggle = (c: string) => setPicked((p) => (p.includes(c) ? p.filter((x) => x !== c) : p.length >= max ? p : [...p, c]));
  return (
    <Card title="Accept clean lines together" id="batch-accept">
      <div className="stack">
        <p className="small">{BATCH_LINE}</p>
        {!b.enabled ? <p className="callout callout-amber small">{b.reason ?? 'Batch accept is off.'}</p>
          : b.eligible.length === 0 ? <p className="muted">No clean lines to accept in this document now.</p> : (
            <fieldset className="check-group">
              <legend className="field-label">Clean lines <span className="legend-hint">({picked.length} of at most {max} picked)</span></legend>
              {b.eligible.map((c) => {
                const x = title(c);
                return (
                  <label key={c} className="radio">
                    <input type="checkbox" checked={picked.includes(c)} disabled={!picked.includes(c) && picked.length >= max} onChange={() => toggle(c)} />
                    <span>{x?.title ?? c}{x?.address ? <span className="small muted"> · {whereCited(x.address)}</span> : null}</span>
                  </label>
                );
              })}
            </fieldset>
          )}
        {accept.isError && <p className="field-error" role="alert">{verdictError(accept.error)}</p>}
        {b.enabled && b.eligible.length > 0 && (
          <div><Button variant="primary" disabled={picked.length === 0 || accept.isPending} onClick={() => accept.mutate()}>
            {accept.isPending ? 'Accepting…' : `Accept ${picked.length} ${picked.length === 1 ? 'line' : 'lines'}`}</Button></div>
        )}
        <p className="small muted">{b.note ?? BATCH_FOOT}</p>
      </div>
    </Card>
  );
}
