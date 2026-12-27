import type { MouseEvent } from 'react';
import { useQuery } from '@tanstack/react-query';
import { adminApi, type HowItWorks } from '../../api/admin';
import { Card, EmptyState, ErrorState, Loading } from '../../components/ui';
import { FlowStepCard } from '../../features/howItWorks/FlowStepCard';
import { ParserList } from '../../features/howItWorks/ParserList';
import { usePageTitle } from '../../hooks/usePageTitle';

const SECTIONS = [{ id: 'flow', title: 'The flow' }, { id: 'parsing', title: 'Parsing rules' }, { id: 'limits', title: 'Known limits' }] as const;

/** How a document gets from RBI's site to readers, read from the server's own code and schedules. */
export function AdminHowItWorksPage() {
  usePageTitle('How it works');
  const q = useQuery({ queryKey: ['how-it-works'], queryFn: adminApi.howItWorks, refetchInterval: 60_000 });
  if (q.isLoading) return <Loading label="Loading how it works" />;
  // A failed refresh keeps what the page last read; only a page with nothing to show gives way to the error.
  if (!q.data) return <ErrorState error={q.error} />;
  return (
    <div className="stack">
      {q.error && <div className="banner" role="status">Couldn't refresh this page. It shows what it last read.</div>}
      <p className="callout callout-blue">
        How a document gets from RBI's site to readers. This page reads the server's own code and schedules, so it changes when they change.
      </p>
      <nav aria-label="On this page" className="jump-to">
        <span className="muted small">Jump to:</span>
        {SECTIONS.map((s) => <a key={s.id} href={`#${s.id}`} onClick={(e) => jumpTo(e, s.id)}>{s.title}</a>)}
      </nav>
      <HowItWorksBody data={q.data} />
    </div>
  );
}

/** Moves the keyboard to the section too, not just the view. */
function jumpTo(e: MouseEvent, id: string) {
  e.preventDefault();
  const el = document.getElementById(id);
  el?.scrollIntoView?.({ block: 'start' });
  el?.focus();
}

function HowItWorksBody({ data: { steps, parsers, limits } }: { data: HowItWorks }) {
  return (
    <>
      <h2 id="flow" tabIndex={-1}>The flow</h2>
      {steps.length === 0 ? <Card><EmptyState icon="calendar" title="Nothing to show yet." /></Card> : (
        <ol className="flow" aria-label="Steps from RBI to readers">
          {steps.map((s, i) => <FlowStepCard key={s.id} step={s} n={i + 1} />)}
        </ol>
      )}
      <h2 id="parsing" tabIndex={-1}>Parsing rules</h2>
      <p className="muted small">How the server reads RBI's pages. Each part describes itself next to its code.</p>
      <ParserList parsers={parsers} />
      <h2 id="limits" tabIndex={-1}>Known limits</h2>
      <Card>
        {limits.length === 0 ? <p className="muted">No known limits listed.</p> : <ul>{limits.map((l) => <li key={l}>{l}</li>)}</ul>}
      </Card>
    </>
  );
}
