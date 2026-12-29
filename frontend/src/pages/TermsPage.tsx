import { Card, PageHeader } from '../components/ui';
import { FULL_TERMS, TERMS_DRAFT_NOTE, TERMS_INTRO, boldParts } from '../features/terms/terms';
import { usePageTitle } from '../hooks/usePageTitle';

/** A line of the terms, with its bold words. */
function Rich({ text }: { text: string }) {
  return <>{boldParts(text).map((p, i) => (p.bold ? <strong key={i}>{p.text}</strong> : <span key={i}>{p.text}</span>))}</>;
}

/** The full terms of use (docs/terms-of-use.md), linked from the short terms at the first export and the weekly email sign-up. */
export function TermsPage() {
  usePageTitle('Terms of use');
  return (
    <div className="stack terms-page">
      <PageHeader title="RBI Simplify: terms of use" subtitle={TERMS_INTRO} />
      <p className="callout callout-amber small" role="note">{TERMS_DRAFT_NOTE}</p>
      <Card>
        {FULL_TERMS.map((s) => (
          <section key={s.heading} className="terms-section">
            <h2 className="sub">{s.heading}</h2>
            {s.blocks.map((b, i) => (typeof b === 'string'
              ? <p key={i}><Rich text={b} /></p>
              : <ul key={i} className="bullets">{b.list.map((x) => <li key={x}><Rich text={x} /></li>)}</ul>))}
          </section>
        ))}
      </Card>
    </div>
  );
}
