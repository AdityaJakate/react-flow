import { createContext, useContext, useId, useRef, useState, type FormEvent, type RefObject } from 'react';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { adminApi, type SuccessorItem, type SuccessorState } from '../../api/admin';
import { fmtInstant, whereCitedTitle } from '../../api/format';
import type { SuccessorKind } from '../../api/types';
import { Button, Card, EmptyState, ErrorState, Loading, Segmented, ServerPager, TextAreaField, TextField, notify, useAnnounce } from '../../components/ui';
import { SuccessorLine } from '../../features/successors/SuccessorLine';
import { CAUSE_TEXT, SUCCESSOR_KINDS, needsCode } from '../../features/successors/successors';
import { usePageTitle } from '../../hooks/usePageTitle';
import { useUrlState } from '../../hooks/useUrlState';

const KEY = ['admin-successors'] as const;
const PAGE_SIZE = 50;
export const SUCCESSOR_NOTE_MAX = 1000;

const STATES: { value: SuccessorState; label: string }[] = [
  { value: 'unknown', label: 'Not known yet' }, { value: 'carried_into', label: 'Carried into' }, { value: 'changed_in', label: 'Changed in' },
  { value: 'dropped_by_rbi', label: 'Dropped by RBI' }, { value: 'editor', label: 'Decided by an editor' }, { value: 'all', label: 'All' },
];

/** "Not known yet (12)" when the server counted them. */
export function stateOptions(counts?: Record<string, number>) {
  return STATES.map((s) => ({ value: s.value, label: counts?.[s.value] != null ? `${s.label} (${counts[s.value].toLocaleString('en-IN')})` : s.label }));
}

const reviewPath = (code: string) => `/admin/review?ob=${encodeURIComponent(code)}`;
const errorText = (e: unknown) => (e instanceof ApiError && [400, 404, 409].includes(e.status) ? e.message : "Couldn't save. Try again.");

/** The list below the filter: where the keyboard goes when a settled duty leaves the list shown. */
const ResultsFocus = createContext<RefObject<HTMLDivElement> | null>(null);

/** Retired duties whose successor the rules couldn't tell (E6), for an editor to settle; and the ones already settled. */
export function AdminSuccessorsPage() {
  usePageTitle('Where retired duties went');
  const { get, set } = useUrlState();
  const asked = get('state') as SuccessorState | undefined;
  const state: SuccessorState = asked && STATES.some((s) => s.value === asked) ? asked : 'unknown';
  const page = Number(get('page') ?? 0) || 0;
  const q = useQuery({ queryKey: [...KEY, state, page], queryFn: () => adminApi.successors(state, page, PAGE_SIZE), retry: false });
  const older = q.error instanceof ApiError && q.error.status === 404;
  const results = useRef<HTMLDivElement>(null);
  return (
    <div className="stack">
      <p className="muted">
        When a document ends or an amendment deletes a paragraph, its duties stop applying. The rules match each one against the live duties
        of the document that replaced it; when they can't tell, it waits here for an editor. An editor's answer is never changed by the rules.
      </p>
      <Segmented label="Retired duties to show" options={stateOptions(q.data?.counts)} value={state}
                 onChange={(v) => set({ state: v === 'unknown' ? undefined : v, page: undefined })} />
      <div ref={results} tabIndex={-1} className="stack results-focus" aria-label="Retired duties">
        <ResultsFocus.Provider value={results}>
          {q.isLoading ? <Loading /> : older ? <EmptyState icon="list" title="This server doesn't record where retired duties went yet" />
            : q.error ? <ErrorState error={q.error} />
            : q.data!.items.length === 0 ? <EmptyState icon="check" title={state === 'unknown' ? 'Every retired duty has a known successor' : 'Nothing to show'} />
            : <>
              {q.data!.items.map((x) => <SuccessorCard key={x.code} item={x} />)}
              <ServerPager page={page} total={q.data!.total} size={PAGE_SIZE} onPage={(p) => set({ page: p ? String(p) : undefined })} />
            </>}
        </ResultsFocus.Provider>
      </div>
    </div>
  );
}

function SuccessorCard({ item }: { item: SuccessorItem }) {
  const [editing, setEditing] = useState(item.successor?.kind === 'unknown' || !item.successor);
  const trigger = useRef<HTMLButtonElement>(null);
  return (
    <Card title={<Link to={reviewPath(item.code)}>{item.title}</Link>} level={3}>
      <p className="small muted">
        <span className="mono">{item.code}</span> · {item.documentTitle ?? item.documentCode}
        {whereCitedTitle(undefined, item.para) ? ` · ${whereCitedTitle(undefined, item.para)}` : ''}
        {item.cause ? ` · ${CAUSE_TEXT[item.cause] ?? item.cause}${item.endKind ? ` (${item.endKind.toLowerCase()})` : ''}` : ''}
      </p>
      {item.quote && <blockquote className="small">{item.quote}</blockquote>}
      <SuccessorLine successor={item.successor} to={reviewPath} />
      {item.decidedAt && <p className="small muted">Decided {fmtInstant(item.decidedAt)}{item.actor ? ` by ${item.actor === 'rules' ? 'the rules' : item.actor}` : ''}</p>}
      {editing ? (
        <SuccessorForm item={item} onCancel={() => { setEditing(false); setTimeout(() => trigger.current?.focus(), 0); }}
                       onSaved={() => setEditing(false)} focusAfter={() => trigger.current} />
      ) : (
        <Button ref={trigger} size="sm" onClick={() => setEditing(true)}>Change where it went</Button>
      )}
    </Card>
  );
}

/**
 * Where it went. After saving, the list is read again and the keyboard goes to "Change where it went" when the duty is
 * still shown, else to the list (a settled duty leaves the "Not known yet" list).
 */
function SuccessorForm({ item, onCancel, onSaved, focusAfter }:
  { item: SuccessorItem; onCancel: () => void; onSaved: () => void; focusAfter: () => HTMLElement | null }) {
  const qc = useQueryClient();
  const announce = useAnnounce();
  const results = useContext(ResultsFocus);
  const name = useId();
  const was = item.successor;
  const [kind, setKind] = useState<SuccessorKind>((was?.kind as SuccessorKind) ?? 'unknown');
  const candidates = item.candidates ?? [];
  const [code, setCode] = useState(was?.code ?? candidates[0]?.code ?? '');
  const [note, setNote] = useState('');
  const [error, setError] = useState<string>();
  const codeBox = useRef<HTMLInputElement>(null);
  const save = useMutation({
    mutationFn: () => adminApi.setSuccessor(item.code, { kind, ...(needsCode(kind) ? { successorCode: code.trim() } : {}), ...(note.trim() ? { note: note.trim() } : {}) }),
    onSuccess: async () => {
      announce('Saved where it went.');
      notify.success('Saved where it went.');
      onSaved();
      await qc.invalidateQueries({ queryKey: KEY });
      setTimeout(() => { const el = focusAfter(); (el?.isConnected ? el : results?.current)?.focus(); }, 0);
    },
    onError: () => qc.invalidateQueries({ queryKey: KEY }),
  });
  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (needsCode(kind) && !code.trim()) { setError('Pick the live duty it went into, or type its code.'); codeBox.current?.focus(); return; }
    setError(undefined);
    save.mutate();
  };
  const picked = candidates.some((c) => c.code === code);
  return (
    <form className="stack successor-form" onSubmit={submit} noValidate>
      <fieldset className="radio-list">
        <legend className="field-label">Where it went</legend>
        {SUCCESSOR_KINDS.map((k) => (
          <label key={k.value} className="radio">
            <input type="radio" name={`${name}-kind`} value={k.value} checked={kind === k.value} onChange={() => { setKind(k.value); setError(undefined); }} />
            <span>{k.label} <span className="small muted">{k.help}</span></span>
          </label>
        ))}
      </fieldset>
      {needsCode(kind) && <>
        {candidates.length > 0 && (
          <fieldset className="radio-list">
            <legend className="field-label">Likely successors</legend>
            {candidates.map((c) => (
              <label key={c.code} className="radio">
                <input type="radio" name={`${name}-code`} value={c.code} checked={code === c.code} onChange={() => { setCode(c.code); setError(undefined); }} />
                <span>{c.title} <span className="small muted">
                  <span className="mono">{c.code}</span>{c.documentTitle ? ` · ${c.documentTitle}` : ''}{c.score != null ? ` · ${Math.round(c.score * 100)}% words shared` : ''}
                </span></span>
              </label>
            ))}
          </fieldset>
        )}
        <TextField ref={codeBox} label={candidates.length ? 'Or the code of another live duty' : 'Code of the live duty it went into'}
                   value={picked ? '' : code} error={error} onChange={(e) => { setCode(e.target.value); setError(undefined); }} />
      </>}
      <TextAreaField label="Note (optional)" rows={2} maxLength={SUCCESSOR_NOTE_MAX} value={note} onChange={(e) => setNote(e.target.value)} />
      {save.isError && <p className="field-error" role="alert">{errorText(save.error)}</p>}
      <div className="form-row">
        <Button type="submit" variant="primary" disabled={save.isPending}>{save.isPending ? 'Saving…' : 'Save'}</Button>
        {was && was.kind !== 'unknown' && <Button onClick={onCancel}>Cancel</Button>}
      </div>
    </form>
  );
}
