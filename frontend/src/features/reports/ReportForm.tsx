import { useEffect, useId, useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { useMutation } from '@tanstack/react-query';
import { api } from '../../api/client';
import { failureText } from '../../api/errors';
import type { Obligation, ReportType } from '../../api/types';
import { Button, TextAreaField, TextField } from '../../components/ui';
import { EMAIL_MAX } from '../digest/digest';
import {
  CONFIDENTIAL_WARNING, CONTACT_NOTICE, MESSAGE_WARN, REPORT_TYPES, TRACKING_LINE, counterText, messageToSend, trackingPath,
  validateReport, type ReportErrors,
} from './report';

const FAILED = { tooMany: 'Too many reports from here. Try again in a few minutes.', failed: "Couldn't send. Your words are still here. Try again." };

type Props = { obligation: Pick<Obligation, 'code' | 'title'>; id?: string; onCancel: () => void };

/**
 * "Looks wrong" on one duty: what kind of thing looks wrong, a few words if the reader likes, and an address if they
 * want a reply. Opens with the keyboard on the first choice. After sending, a link to follow the report.
 */
export function ReportForm({ obligation, id, onCancel }: Props) {
  const [type, setType] = useState<ReportType>();
  const [message, setMessage] = useState('');
  const [contact, setContact] = useState('');
  const [errors, setErrors] = useState<ReportErrors>({});
  const firstChoice = useRef<HTMLInputElement>(null);
  const messageRef = useRef<HTMLTextAreaElement>(null);
  const contactRef = useRef<HTMLInputElement>(null);
  const thanks = useRef<HTMLDivElement>(null);
  const titleId = `${id ?? 'report'}-title`;
  const typeErrorId = useId();
  const send = useMutation({
    mutationFn: (t: ReportType) => api.report({ obligationCode: obligation.code, type: t, message: messageToSend(t, message), contact: contact.trim() || undefined }),
  });

  useEffect(() => firstChoice.current?.focus(), []);
  useEffect(() => { if (send.isSuccess) thanks.current?.focus(); }, [send.isSuccess]);

  const submit = (e: FormEvent) => {
    e.preventDefault();
    const found = validateReport({ type, message, contact });
    setErrors(found);
    if (found.type) { firstChoice.current?.focus(); return; }
    if (found.message) { messageRef.current?.focus(); return; }
    if (found.contact) { contactRef.current?.focus(); return; }
    send.mutate(type!);
  };

  const token = send.data?.token;
  return (
    <section id={id} className="report-form" aria-labelledby={titleId}>
      <h3 id={titleId}>What looks wrong?</h3>
      <p className="small muted">About: {obligation.title}</p>
      {send.isSuccess ? (
        <div ref={thanks} tabIndex={-1} role="status" className="callout callout-blue">
          <p className="callout-text">Thanks. An editor will read it.</p>
          {token && <p className="callout-text">Follow it here: <Link to={trackingPath(token)}>your report's status</Link>. Keep this link: it is the only way back to it.</p>}
        </div>
      ) : (
        <form className="stack" onSubmit={submit} noValidate>
          <fieldset className="radio-list" aria-describedby={errors.type ? typeErrorId : undefined}>
            <legend className="field-label">Pick one</legend>
            {REPORT_TYPES.map((t, i) => (
              <label key={t.value} className="radio">
                <input ref={i === 0 ? firstChoice : undefined} type="radio" name={`${titleId}-type`} value={t.value} checked={type === t.value}
                       aria-invalid={errors.type ? true : undefined}
                       onChange={() => { setType(t.value); setErrors((x) => ({ ...x, type: undefined })); }} />
                {t.label}
              </label>
            ))}
            {errors.type && <span id={typeErrorId} className="field-error">{errors.type}</span>}
          </fieldset>
          <TextAreaField ref={messageRef} label="Tell us more (optional)" rows={3} value={message} error={errors.message}
                         help="Say which words, date or paragraph look wrong. Up to 2,000 characters."
                         onChange={(e) => { setMessage(e.target.value); setErrors((x) => ({ ...x, message: undefined })); }}
                         after={<>
                           <span aria-hidden>{counterText(message.length)}</span>
                           <span className="sr-only" aria-live="polite">{message.length >= MESSAGE_WARN ? counterText(message.length) : ''}</span>
                         </>} />
          <p className="small warn-line">{CONFIDENTIAL_WARNING}</p>
          <TextField ref={contactRef} label="Email, if you'd like a reply (optional)" type="email" autoComplete="email" maxLength={EMAIL_MAX} value={contact}
                     error={errors.contact} help={CONTACT_NOTICE}
                     onChange={(e) => { setContact(e.target.value); setErrors((x) => ({ ...x, contact: undefined })); }} />
          {send.isError && <p className="field-error" role="alert">{failureText(send.error, FAILED)}</p>}
          <div className="form-row">
            <Button variant="primary" type="submit" disabled={send.isPending}>{send.isPending ? 'Sending…' : 'Send report'}</Button>
            <Button onClick={onCancel}>Cancel</Button>
          </div>
          <p className="small muted">{TRACKING_LINE}</p>
        </form>
      )}
    </section>
  );
}
