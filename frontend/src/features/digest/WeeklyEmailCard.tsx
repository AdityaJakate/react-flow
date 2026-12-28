import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useMutation, useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import { failureText } from '../../api/errors';
import type { Profile } from '../../api/types';
import { Button, Card, TextButton, TextField } from '../../components/ui';
import { ShortTerms, TermsLink, useShortTerms } from '../terms/ShortTerms';
import { TERMS_VERSION } from '../terms/terms';
import { gateText, gateUnmet } from '../trust/gate';
import { EMAIL_MAX, answersText, emailError, privacyNote } from './digest';
import { useDigestAvailability } from './useDigest';

export const WEEKLY_EMAIL_ID = 'weekly-email';

const FAILED = { tooMany: 'Too many tries from here. Wait a minute and try again.', failed: "Couldn't send the link just now. Try again in a few minutes." };

/**
 * The weekly email sign-up, for a visitor with saved answers on a site where mail is set up. The address goes to the
 * server only: it is never kept in the browser.
 */
export function WeeklyEmailCard({ profile }: { profile?: Profile }) {
  const digest = useDigestAvailability();
  const meta = useQuery({ queryKey: ['meta'], queryFn: api.meta, staleTime: 3600_000 });
  if (!profile?.entityType || !digest.data?.available) return null;
  const type = meta.data?.entityTypes.find((t) => t.code === profile.entityType);
  const { gate } = digest.data;
  return (
    <Card id={WEEKLY_EMAIL_ID} title="Weekly email">
      <p>On Mondays: new and changed documents that match your answers, and duties due in the next 30 days. No email in a week with nothing new.</p>
      {gateUnmet(gate) && <p className="note">{gateText(gate)} Emails start once this register has finished its checks. You can sign up now.</p>}
      <SignUp profile={profile} answers={answersText(profile, type)} />
    </Card>
  );
}

function SignUp({ profile, answers }: { profile: Profile; answers: string }) {
  const [email, setEmail] = useState('');
  const [invalid, setInvalid] = useState<string>();
  const input = useRef<HTMLInputElement>(null);
  const sent = useRef<HTMLParagraphElement>(null);
  const terms = useShortTerms();
  const send = useMutation({ mutationFn: (address: string) => api.subscribe(address, profile, TERMS_VERSION) });
  // The form goes away on success, so the keyboard moves to what replaced it rather than to the page's top.
  useEffect(() => { if (send.isSuccess) sent.current?.focus(); }, [send.isSuccess]);

  const submit = (e: FormEvent) => {
    e.preventDefault();
    const problem = emailError(email);
    setInvalid(problem);
    if (problem) { input.current?.focus(); return; }
    terms.seen();
    send.mutate(email.trim());
  };
  const again = () => {
    send.reset();
    setEmail('');
    // The field comes back on the next render.
    setTimeout(() => input.current?.focus(), 0);
  };

  if (send.isSuccess) {
    return (
      <div className="stack">
        <p ref={sent} tabIndex={-1} role="status" className="callout callout-blue">
          Check your inbox. If {send.variables} is right, a confirm link is on its way. Nothing is sent until you click it.
        </p>
        <TextButton onClick={again}>Use a different address</TextButton>
      </div>
    );
  }
  return (
    <form className="stack weekly-email-form" onSubmit={submit} noValidate>
      <TextField ref={input} label="Email address" type="email" autoComplete="email" maxLength={EMAIL_MAX} value={email}
                 onChange={(e) => { setEmail(e.target.value); setInvalid(undefined); }} error={invalid} />
      <p className="small muted">{privacyNote(answers)}</p>
      {terms.show ? <ShortTerms /> : <TermsLink />}
      {send.isError && <p className="field-error" role="alert">{failureText(send.error, FAILED)}</p>}
      <div><Button variant="primary" type="submit" disabled={send.isPending}>{send.isPending ? 'Sending…' : 'Send me a confirm link'}</Button></div>
    </form>
  );
}
