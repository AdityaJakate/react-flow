import { whereCited } from '../../api/format';
import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useQuery } from '@tanstack/react-query';
import { adminApi, type NewDuty, type ReviewItem, type SplitDuty } from '../../api/admin';
import type { DutyType } from '../../api/types';
import { DUTY_TYPES, dutyTypeLabel } from '../../components/DutyBadges';
import { Button, ErrorState, Loading, SelectField, TextAreaField, TextField } from '../../components/ui';
import { reviewKeys } from './useReviewMutation';

const MAX_PARTS = 10;
const MAX_MERGE = 10;
/** How many of the document's lines the merge list reads. */
const CANDIDATES = 100;

type Part = { title: string; plain: string; dueText: string; para: string };
const blankPart = (para: string): Part => ({ title: '', plain: '', dueText: '', para });

/** What is wrong with the parts of a split; undefined when they can go. */
export function splitError(parts: Part[]): string | undefined {
  const named = parts.filter((p) => p.title.trim());
  if (named.length < 2) return 'A split needs at least two duties, each with a Must do line.';
  if (named.length < parts.length) return 'Give every duty a Must do line, or remove it.';
  return undefined;
}

/** Split one line into two to ten duties. The original is retired as "split into" the new ones. */
export function SplitForm({ item, busy, onSubmit, onCancel }:
  { item: ReviewItem; busy: boolean; onSubmit: (parts: SplitDuty[]) => void; onCancel: () => void }) {
  const para = item.para ?? '';
  const [parts, setParts] = useState<Part[]>(() => [{ ...blankPart(para), title: item.title, plain: item.plain ?? '', dueText: item.dueText ?? '' }, blankPart(para)]);
  const [error, setError] = useState<string>();
  const first = useRef<HTMLInputElement>(null);
  useEffect(() => first.current?.focus(), []);
  const set = (i: number, patch: Partial<Part>) => { setParts((ps) => ps.map((p, j) => (j === i ? { ...p, ...patch } : p))); setError(undefined); };
  const submit = (e: FormEvent) => {
    e.preventDefault();
    const problem = splitError(parts);
    setError(problem);
    if (problem) return;
    onSubmit(parts.map((p) => ({ title: p.title.trim(), plain: p.plain.trim() || undefined, dueText: p.dueText.trim() || undefined, para: p.para.trim() || undefined })));
  };
  return (
    <form className="stack duty-form" onSubmit={submit} noValidate aria-labelledby="split-title">
      <h3 id="split-title" className="sub">Split into separate duties</h3>
      <p className="small muted">The line is retired as "split into" the new duties, which are marked checked by you. A split can't be taken back.</p>
      {parts.map((p, i) => (
        <fieldset key={i} className="split-part">
          <legend className="field-label">Duty {i + 1}</legend>
          <div className="ai-line-grid">
            <TextField ref={i === 0 ? first : undefined} label="Must do" value={p.title} onChange={(e) => set(i, { title: e.target.value })} />
            <TextField label="By when" value={p.dueText} onChange={(e) => set(i, { dueText: e.target.value })} />
            <TextField label="Citation (paragraph)" value={p.para} onChange={(e) => set(i, { para: e.target.value })} />
          </div>
          <TextAreaField label="Plain line" rows={2} value={p.plain} onChange={(e) => set(i, { plain: e.target.value })} />
          {parts.length > 2 && <Button size="sm" variant="ghost" icon="trash" onClick={() => setParts((ps) => ps.filter((_, j) => j !== i))}>Remove duty {i + 1}</Button>}
        </fieldset>
      ))}
      {error && <p className="field-error" role="alert">{error}</p>}
      <div className="form-row">
        {parts.length < MAX_PARTS && <Button size="sm" icon="plus" onClick={() => setParts((ps) => [...ps, blankPart(para)])}>Add another duty</Button>}
        <Button variant="primary" type="submit" disabled={busy}>{busy ? 'Splitting…' : 'Split'}</Button>
        <Button variant="ghost" onClick={onCancel}>Cancel</Button>
      </div>
    </form>
  );
}

/** Merge other duties of the same document into this one: this one keeps its code, the others are retired. */
export function MergeForm({ item, busy, onSubmit, onCancel, onPick }:
  { item: ReviewItem; busy: boolean; onSubmit: (codes: string[]) => void; onCancel: () => void; onPick?: (picked: ReviewItem[]) => void }) {
  // Document mode lists every live duty of the document, to check or checked, whatever the state. Under the queue's
  // key, so every verdict (a failed merge check bringing duties back, too) refreshes it.
  const q = useQuery({
    queryKey: [...reviewKeys.queue, 'merge-candidates', item.documentCode],
    queryFn: async () => {
      const page = await adminApi.reviewQueue({ mode: 'document', document: item.documentCode, size: CANDIDATES });
      return { items: page.items, cut: page.total > page.items.length };
    },
  });
  const [picked, setPicked] = useState<string[]>([]);
  const [error, setError] = useState<string>();
  const others = (q.data?.items ?? []).filter((x) => x.code !== item.code && !x.retiredAt && x.secondCheck?.state !== 'pending');
  const toggle = (code: string) => {
    setError(undefined);
    const next = picked.includes(code) ? picked.filter((c) => c !== code) : [...picked, code];
    setPicked(next);
    // The picked duties go up to the verdict note: merging a high-risk one away waits for a second editor.
    onPick?.(others.filter((x) => next.includes(x.code)));
  };
  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (picked.length === 0) { setError('Pick at least one duty to merge into this one.'); return; }
    if (picked.length > MAX_MERGE) { setError('Merge at most 10 duties at a time.'); return; }
    onSubmit(picked);
  };
  return (
    <form className="stack duty-form" onSubmit={submit} noValidate aria-labelledby="merge-title">
      <h3 id="merge-title" className="sub">Merge into this duty</h3>
      <p className="small muted">This duty keeps its code and is marked checked by you. The ones you pick are retired as "merged into" it. A merge can't be taken back.</p>
      {q.isLoading ? <Loading label="Loading this document's duties" /> : q.error ? <ErrorState error={q.error} /> : others.length === 0
        ? <p className="muted">No other duties in this document.</p> : (
          <fieldset className="check-group">
            <legend className="field-label">Duties of {item.documentTitle} <span className="legend-hint">(up to 10)</span></legend>
            {others.map((x) => (
              <label key={x.code} className="radio">
                <input type="checkbox" checked={picked.includes(x.code)} onChange={() => toggle(x.code)} />
                <span>{x.title} <span className="small muted">{whereCited(x.address, x.para) ?? ''} · {x.code}</span></span>
              </label>
            ))}
          </fieldset>
        )}
      {q.data?.cut && <p className="small muted">Only the first {CANDIDATES} lines of this document are listed.</p>}
      {error && <p className="field-error" role="alert">{error}</p>}
      <div className="form-row">
        <Button variant="primary" type="submit" disabled={busy || others.length === 0}>{busy ? 'Merging…' : picked.length ? `Merge ${picked.length} into this one` : 'Merge into this one'}</Button>
        <Button variant="ghost" onClick={onCancel}>Cancel</Button>
      </div>
    </form>
  );
}

/** A duty RBI's text sets that AI missed, written by the editor for the same document. */
export function AddDutyForm({ item, busy, onSubmit, onCancel }:
  { item: ReviewItem; busy: boolean; onSubmit: (d: NewDuty) => void; onCancel: () => void }) {
  const [d, setD] = useState({ title: '', plain: '', dueText: '', para: item.para ?? '', quote: '', dutyType: 'process' as DutyType });
  const [errors, setErrors] = useState<{ title?: string; para?: string }>({});
  const first = useRef<HTMLInputElement>(null);
  const paraRef = useRef<HTMLInputElement>(null);
  useEffect(() => first.current?.focus(), []);
  const set = (patch: Partial<typeof d>) => { setD((x) => ({ ...x, ...patch })); setErrors({}); };
  const submit = (e: FormEvent) => {
    e.preventDefault();
    const found = { title: d.title.trim() ? undefined : 'Write what the entity must do.', para: d.para.trim() ? undefined : 'Name the paragraph RBI sets it in.' };
    setErrors(found);
    if (found.title) { first.current?.focus(); return; }
    if (found.para) { paraRef.current?.focus(); return; }
    onSubmit({ title: d.title.trim(), para: d.para.trim(), plain: d.plain.trim() || undefined, dueText: d.dueText.trim() || undefined,
      quote: d.quote.trim() || undefined, dutyType: d.dutyType, functions: [] });
  };
  return (
    <form className="stack duty-form" onSubmit={submit} noValidate aria-labelledby="add-title">
      <h3 id="add-title" className="sub">Add a missed duty</h3>
      <p className="small muted">For a duty in {item.documentTitle} that no line covers. It is written by you, so it shows as checked by an editor (a high-risk one waits for a second check).</p>
      <div className="ai-line-grid">
        <TextField ref={first} label="Must do" value={d.title} error={errors.title} onChange={(e) => set({ title: e.target.value })} />
        <TextField ref={paraRef} label="Citation (paragraph)" value={d.para} error={errors.para} onChange={(e) => set({ para: e.target.value })} />
        <TextField label="By when" value={d.dueText} onChange={(e) => set({ dueText: e.target.value })} />
        <SelectField label="Duty type" value={d.dutyType} onChange={(e) => set({ dutyType: e.target.value as DutyType })}>
          {DUTY_TYPES.map((t) => <option key={t} value={t}>{dutyTypeLabel(t)}</option>)}
        </SelectField>
      </div>
      <TextAreaField label="Plain line" rows={2} value={d.plain} onChange={(e) => set({ plain: e.target.value })} />
      <TextAreaField label="RBI's exact sentence (optional)" rows={2} value={d.quote} help="Copy it from RBI's text, word for word, so the checks can find it."
                     onChange={(e) => set({ quote: e.target.value })} />
      <div className="form-row">
        <Button variant="primary" type="submit" disabled={busy}>{busy ? 'Adding…' : 'Add the duty'}</Button>
        <Button variant="ghost" onClick={onCancel}>Cancel</Button>
      </div>
    </form>
  );
}
