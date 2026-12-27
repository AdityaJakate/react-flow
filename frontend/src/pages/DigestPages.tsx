import { useEffect, useRef, type ReactNode } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useMutation } from '@tanstack/react-query';
import { api } from '../api/client';
import { Button, Card, LinkButton, PageHeader } from '../components/ui';
import { DIGEST_OUTCOMES, outcomeOf, type DigestOutcome } from '../features/digest/digest';
import { usePageTitle } from '../hooks/usePageTitle';

/** What happened, with a way back to Overview. The heading takes focus, so a screen reader hears the outcome. */
function Outcome({ outcome }: { outcome: DigestOutcome }) {
  const heading = useRef<HTMLHeadingElement>(null);
  useEffect(() => heading.current?.focus(), [outcome]);
  const { title, body } = DIGEST_OUTCOMES[outcome];
  return (
    <Card>
      <div className="stack digest-outcome">
        <h2 ref={heading} tabIndex={-1}>{title}</h2>
        <p>{body}</p>
        <LinkButton to="/overview" variant="primary">Go to Overview</LinkButton>
      </div>
    </Card>
  );
}

function DigestPage({ children }: { children: ReactNode }) {
  usePageTitle('Weekly email');
  return <><PageHeader title="Weekly email" /><div className="digest-page">{children}</div></>;
}

type DigestAction = {
  title: string; body: string; button: string; busy: string;
  /** What a link without a token means. */
  invalid: DigestOutcome;
  run: (token: string) => Promise<DigestOutcome>;
};

const ACTIONS: Record<'confirm' | 'stop', DigestAction> = {
  confirm: {
    title: 'Confirm your weekly email', body: 'Press Confirm to start the weekly email for this address. Nothing is sent until you do.',
    button: 'Confirm', busy: 'Confirming…', invalid: 'confirmInvalid',
    run: async (token) => ((await api.confirmDigest(token))?.status === 'confirmed' ? 'confirmed' : 'confirmInvalid'),
  },
  stop: {
    title: 'Stop the weekly email', body: 'Press Stop and no more weekly emails come to this address.',
    button: 'Stop', busy: 'Stopping…', invalid: 'stopInvalid',
    run: async (token) => { await api.stopDigest(token); return 'stopped'; },
  },
};

/**
 * The page an email's link opens. Mail scanners open links by themselves, so nothing changes until the reader
 * presses the button, which posts to the API.
 */
export function DigestActionPage({ action }: { action: 'confirm' | 'stop' }) {
  const [params] = useSearchParams();
  const token = params.get('token') ?? '';
  const a = ACTIONS[action];
  const run = useMutation({ mutationFn: () => a.run(token) });
  if (!token) return <DigestPage><Outcome outcome={a.invalid} /></DigestPage>;
  if (run.data) return <DigestPage><Outcome outcome={run.data} /></DigestPage>;
  return (
    <DigestPage>
      <Card title={a.title}>
        <div className="stack">
          <p>{a.body}</p>
          {run.isError && <p className="field-error" role="alert">Couldn't reach the server. Try again in a minute.</p>}
          <div><Button variant="primary" onClick={() => run.mutate()} disabled={run.isPending}>{run.isPending ? a.busy : a.button}</Button></div>
        </div>
      </Card>
    </DigestPage>
  );
}

/** Where the API's own links land: `/digest/confirmed` and `/digest/stopped`, with `?status=invalid` for a bad link. */
export function DigestResultPage({ page }: { page: 'confirmed' | 'stopped' }) {
  const [params] = useSearchParams();
  return <DigestPage><Outcome outcome={outcomeOf(page, params.get('status'))} /></DigestPage>;
}
