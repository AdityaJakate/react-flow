import { useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { adminApi, type AmendmentItem, type AmendmentRunResult, type AmendmentStatusFilter } from '../../api/admin';
import { fmtDate, fmtInstant } from '../../api/format';
import { Badge, Button, Card, EmptyState, ErrorState, Loading, Segmented, TextAreaField, notify, useAnnounce } from '../../components/ui';
import {
  NOTE_MAX, canMarkManual, canRetry, filterOptions, groupByAmendment, itemWords, statusLook, type AmendmentGroup,
} from '../../features/amendments/amendments';
import { useUrlState } from '../../hooks/useUrlState';
import { usePageTitle } from '../../hooks/usePageTitle';

const KEY = ['admin-amendments'] as const;
const docPath = (code: string) => `/documents/${encodeURIComponent(code)}`;
const errorText = (e: unknown) => (e instanceof ApiError && [400, 409].includes(e.status) ? e.message : "Couldn't save. Try again.");

/** Amendments applied to their parents' text (E4): what each operation does, whether it went in, why not, and the fixes. */
export function AdminAmendmentsPage() {
  usePageTitle('Amendments');
  const { get, set } = useUrlState();
  const asked = get('status') as AmendmentStatusFilter | undefined;
  const status: AmendmentStatusFilter = asked && ['failed', 'pending', 'applied', 'manual', 'all'].includes(asked) ? asked : 'failed';
  const q = useQuery({ queryKey: [...KEY, status], queryFn: () => adminApi.amendments(status), retry: false });
  const older = q.error instanceof ApiError && q.error.status === 404;
  return (
    <div className="stack">
      <p className="muted">
        Each amendment's instructions, read from its text and applied to its parent's paragraphs as new versions from the day it takes effect.
        An instruction whose words or paragraph aren't found changes nothing and is listed here as failed.
      </p>
      <Segmented label="Operations to show" options={filterOptions(q.data?.counts)} value={status} onChange={(v) => set({ status: v === 'failed' ? undefined : v })} />
      {q.isLoading ? <Loading /> : older ? <EmptyState icon="list" title="This server doesn't apply amendments yet" />
        : q.error ? <ErrorState error={q.error} />
        : q.data!.items.length === 0 ? <EmptyState icon="check" title={status === 'failed' ? 'No failed operations' : 'Nothing to show'} />
        : groupByAmendment(q.data!.items).map((g) => <AmendmentCard key={`${g.code}-${g.parentCode}`} group={g} />)}
    </div>
  );
}

/** Retry or mark by hand: says the server's message, then reads the list again. */
function useAmendmentRun(run: (code: string) => Promise<AmendmentRunResult>) {
  const qc = useQueryClient();
  const announce = useAnnounce();
  return useMutation({
    mutationFn: run,
    onSuccess: (r) => { const m = r?.message ?? 'Saved.'; announce(m); notify.success(m); },
    onSettled: () => qc.invalidateQueries({ queryKey: KEY }),
  });
}

function AmendmentCard({ group }: { group: AmendmentGroup }) {
  const retry = useAmendmentRun((code) => adminApi.applyAmendment(code));
  return (
    <Card title={<Link to={docPath(group.code)}>{group.title ?? group.code}</Link>}
          actions={canRetry(group.items) && (
            <Button icon="refresh" disabled={retry.isPending} onClick={() => retry.mutate(group.code)}>{retry.isPending ? 'Trying again…' : 'Retry'}</Button>
          )}>
      <p className="small muted">
        Changes <Link to={docPath(group.parentCode)}>{group.parentTitle ?? group.parentCode}</Link>
        {group.effectiveOn ? ` · takes effect ${fmtDate(group.effectiveOn)}` : ' · the day it takes effect isn\'t known yet'}
      </p>
      {retry.isError && <p className="field-error" role="alert">{errorText(retry.error)}</p>}
      <ol className="rows compact amendment-ops" aria-label={`Operations of ${group.title ?? group.code}`}>
        {group.items.map((i) => <OperationRow key={i.id} item={i} />)}
      </ol>
    </Card>
  );
}

function OperationRow({ item }: { item: AmendmentItem }) {
  const look = statusLook(item.status);
  const [open, setOpen] = useState(false);
  const trigger = useRef<HTMLButtonElement>(null);
  const row = useRef<HTMLLIElement>(null);
  // Cancel gives the keyboard back to the button; once saved the button is gone, so the row takes it.
  const close = (saved = false) => { setOpen(false); setTimeout(() => (saved ? row.current : trigger.current)?.focus(), 0); };
  return (
    <li className="row" ref={row} tabIndex={-1}>
      <div className="row-main">
        <div className="row-title">{itemWords(item)}</div>
        {item.reason && <p className={item.status === 'failed' ? 'small field-error amendment-reason' : 'small muted'}>{item.reason}</p>}
        {item.sentence && <p className="small muted">RBI's words: <q>{item.sentence}</q></p>}
        <div className="row-meta">
          {item.appliedAt && <span>Applied {fmtInstant(item.appliedAt)}</span>}
          {item.status === 'manual' && <span>By hand{item.decidedBy ? `: ${item.decidedBy}` : ''}{item.note ? `. ${item.note}` : ''}</span>}
        </div>
        {open && <ManualForm item={item} onDone={close} />}
      </div>
      <div className="row-side">
        <Badge tone={look.tone}>{look.label}</Badge>
        {canMarkManual(item) && !open && (
          <Button ref={trigger} size="sm" aria-expanded={open} onClick={() => setOpen(true)}>Applied by hand</Button>
        )}
      </div>
    </li>
  );
}

/** Says an editor applied the operation by hand; the note says how. */
function ManualForm({ item, onDone }: { item: AmendmentItem; onDone: (saved?: boolean) => void }) {
  const [note, setNote] = useState('');
  const [error, setError] = useState<string>();
  const box = useRef<HTMLTextAreaElement>(null);
  const save = useAmendmentRun(() => adminApi.markAmendmentManual(item.amendmentCode, note.trim(), [item.id]));
  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (!note.trim()) { setError('Say how you applied it, so the next editor knows.'); box.current?.focus(); return; }
    save.mutate(item.amendmentCode, { onSuccess: () => onDone(true) });
  };
  return (
    <form className="stack manual-form" onSubmit={submit} noValidate>
      <TextAreaField ref={box} label="How you applied it (needed)" rows={2} maxLength={NOTE_MAX} value={note} error={error} autoFocus
                     onChange={(e) => { setNote(e.target.value); setError(undefined); }} />
      {save.isError && <p className="field-error" role="alert">{errorText(save.error)}</p>}
      <div className="form-row">
        <Button type="submit" variant="primary" disabled={save.isPending}>{save.isPending ? 'Saving…' : 'Save: applied by hand'}</Button>
        <Button onClick={() => onDone()}>Cancel</Button>
      </div>
    </form>
  );
}
