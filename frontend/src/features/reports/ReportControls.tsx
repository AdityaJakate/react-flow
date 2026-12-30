import { useEffect, useId, useRef, useState, type FormEvent } from 'react';
import { useMutation } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { adminApi, type ReportView } from '../../api/admin';
import type { ReportProgress } from '../../api/types';
import { Badge, Button, SelectField, TextAreaField, TextButton, useAnnounce } from '../../components/ui';
import { REPORT_STATUSES, contactShown, deleteAfterText, hasProgress, statusBadge } from './reportsAdmin';
import type { ReportChange } from './useReports';

export const NOTE_MAX = 500;

/** The report's status as a badge. */
export function ReportStatusBadge({ report }: { report: Pick<ReportView, 'status' | 'statusLabel'> }) {
  const b = statusBadge(report);
  return <Badge tone={b.tone}>{b.text}</Badge>;
}

/** `onChange` sets the status; its `saved` runs once the server has it, so the form stays open (with the note) on a failure. */
type ControlProps = { report: ReportView; onChange: (c: ReportChange, saved?: () => void) => void; busy: boolean; title: string };

/**
 * Phase 2: Change status opens a status select and the note the reader sees on their tracking page. An older server's
 * report keeps Mark done and Reopen.
 */
export function ReportStatusControl({ report: r, onChange, busy, title }: ControlProps) {
  const [open, setOpen] = useState(false);
  const trigger = useRef<HTMLButtonElement>(null);
  const close = () => { setOpen(false); setTimeout(() => trigger.current?.focus(), 0); };
  if (!hasProgress(r)) {
    return r.status === 'done'
      ? <Button size="sm" variant="ghost" icon="refresh" aria-label={`Reopen: ${title}`} disabled={busy} onClick={() => onChange({ report: r })}>Reopen</Button>
      : <Button size="sm" icon="check" aria-label={`Mark done: ${title}`} disabled={busy} onClick={() => onChange({ report: r })}>Mark done</Button>;
  }
  if (!open) {
    return <Button ref={trigger} size="sm" icon="edit" aria-label={`Change status: ${title}`} disabled={busy} onClick={() => setOpen(true)}>Change status</Button>;
  }
  return <StatusForm report={r} busy={busy} onCancel={close} onSave={(to, note) => onChange({ report: r, to, note }, () => setOpen(false))} />;
}

function StatusForm({ report: r, busy, onCancel, onSave }:
  { report: ReportView; busy: boolean; onCancel: () => void; onSave: (to: ReportProgress, note?: string) => void }) {
  const [to, setTo] = useState<ReportProgress>(r.status as ReportProgress);
  const [note, setNote] = useState(r.statusNote ?? '');
  const [error, setError] = useState<string>();
  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (note.trim().length > NOTE_MAX) { setError('Keep the note under 500 characters.'); return; }
    onSave(to, note.trim() || undefined);
  };
  return (
    <form className="stack status-form" onSubmit={submit} noValidate>
      <SelectField label="Status" value={to} onChange={(e) => setTo(e.target.value as ReportProgress)} autoFocus>
        {REPORT_STATUSES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
      </SelectField>
      <TextAreaField label="Note for the reader (optional)" rows={2} value={note} error={error}
                     help="Shown on the reader's tracking page, with the status. Say why, in a sentence. Up to 500 characters."
                     onChange={(e) => { setNote(e.target.value); setError(undefined); }} />
      <div className="form-row">
        <Button size="sm" variant="primary" type="submit" disabled={busy}>{busy ? 'Saving…' : 'Save status'}</Button>
        <Button size="sm" variant="ghost" onClick={onCancel}>Cancel</Button>
      </div>
    </form>
  );
}

/**
 * Who sent it: masked ("a***@gmail.com") with Reveal on a phase 2 server, which the server logs; as typed on an older
 * one; or Not given. Once the report is closed, the day the contact is deleted.
 */
export function ContactCell({ report: r }: { report: ReportView }) {
  const shown = contactShown(r);
  const announce = useAnnounce();
  const hintId = useId();
  const contact = useRef<HTMLSpanElement>(null);
  const reveal = useMutation({ mutationFn: () => adminApi.revealContact(r.id), onSuccess: () => announce('Contact shown. Revealing it was logged.') });
  // Reveal goes away once pressed, so the keyboard moves to the contact it showed.
  useEffect(() => { if (reveal.isSuccess) contact.current?.focus(); }, [reveal.isSuccess]);
  if (!shown) return <span className="muted">Not given</span>;
  const deleteAfter = deleteAfterText(reveal.data?.deleteAfter ?? r.contactDeleteAfter);
  const canReveal = r.hasContact && !reveal.data;
  return (
    <span className="contact-cell">
      <span ref={contact} tabIndex={reveal.isSuccess ? -1 : undefined} className="mono">{reveal.data?.contact ?? shown}</span>
      {canReveal && <>
        <TextButton aria-describedby={hintId} disabled={reveal.isPending} onClick={() => reveal.mutate()}>{reveal.isPending ? 'Revealing…' : 'Reveal'}</TextButton>
        <span id={hintId} className="sr-only">Shows the full contact. Each reveal is logged. Use it only to reply about this report.</span>
      </>}
      {reveal.isError && <span className="field-error" role="alert">
        {reveal.error instanceof ApiError && reveal.error.status === 404 ? 'The contact was deleted.' : "Couldn't show it. Try again."}</span>}
      {deleteAfter && <span className="cell-sub">{deleteAfter}</span>}
    </span>
  );
}
