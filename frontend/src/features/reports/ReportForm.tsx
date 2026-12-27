import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useMutation } from '@tanstack/react-query';
import { api } from '../../api/client';
import { failureText } from '../../api/errors';
import type { Obligation } from '../../api/types';
import { Button, TextAreaField, TextField } from '../../components/ui';
import { EMAIL_MAX } from '../digest/digest';
import { MESSAGE_WARN, counterText, validateReport, type ReportErrors } from './report';

const FAILED = { tooMany: 'Too many reports from here. Try again in a few minutes.', failed: "Couldn't send. Your words are still here. Try again." };

type Props = { obligation: Pick<Obligation, 'code' | 'title'>; id?: string; onCancel: () => void };

/** "Report an error" on one duty: what's wrong and, if the reader wants a reply, an address. Opens with the keyboard in the text box. */
export function ReportForm({ obligation, id, onCancel }: Props) {
  const [message, setMessage] = useState('');
  const [contact, setContact] = useState('');
  const [errors, setErrors] = useState<ReportErrors>({});
  const messageRef = useRef<HTMLTextAreaElement>(null);
  const contactRef = useRef<HTMLInputElement>(null);
  const thanks = useRef<HTMLParagraphElement>(null);
  const send = useMutation({ mutationFn: () => api.report({ obligationCode: obligation.code, message: message.trim(), contact: contact.trim() || undefined }) });

  useEffect(() => messageRef.current?.focus(), []);
  useEffect(() => { if (send.isSuccess) thanks.current?.focus(); }, [send.isSuccess]);

  const submit = (e: FormEvent) => {
    e.preventDefault();
    const found = validateReport({ message, contact });
    setErrors(found);
    if (found.message) { messageRef.current?.focus(); return; }
    if (found.contact) { contactRef.current?.focus(); return; }
    send.mutate();
  };

  return (
    <section id={id} className="report-form" aria-labelledby={`${id ?? 'report'}-title`}>
      <h3 id={`${id ?? 'report'}-title`}>Report an error</h3>
      <p className="small">Tell us what's wrong. An editor reads every report.</p>
      <p className="small muted">About: {obligation.title}</p>
      {send.isSuccess ? (
        <p ref={thanks} tabIndex={-1} role="status" className="callout callout-blue">Thanks. An editor will read it.</p>
      ) : (
        <form className="stack" onSubmit={submit} noValidate>
          <TextAreaField ref={messageRef} label="What's wrong" rows={4} value={message} error={errors.message}
                         help="Say which words, date or paragraph look wrong. 10 to 2,000 characters."
                         onChange={(e) => { setMessage(e.target.value); setErrors((x) => ({ ...x, message: undefined })); }}
                         after={<>
                           <span aria-hidden>{counterText(message.length)}</span>
                           <span className="sr-only" aria-live="polite">{message.length >= MESSAGE_WARN ? counterText(message.length) : ''}</span>
                         </>} />
          <TextField ref={contactRef} label="Your email (optional)" type="email" autoComplete="email" maxLength={EMAIL_MAX} value={contact}
                     error={errors.contact} help="Only if you'd like a reply. We keep it with this report and nothing else."
                     onChange={(e) => { setContact(e.target.value); setErrors((x) => ({ ...x, contact: undefined })); }} />
          {send.isError && <p className="field-error" role="alert">{failureText(send.error, FAILED)}</p>}
          <div className="form-row">
            <Button variant="primary" type="submit" disabled={send.isPending}>{send.isPending ? 'Sending…' : 'Send report'}</Button>
            <Button onClick={onCancel}>Cancel</Button>
          </div>
        </form>
      )}
    </section>
  );
}

