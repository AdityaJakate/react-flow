import { Card, PageHeader } from '../components/ui';
import { FULL_TERMS } from '../features/terms/terms';
import { usePageTitle } from '../hooks/usePageTitle';

/** The full terms of use, linked from the short terms at the first export and the weekly email sign-up. */
export function TermsPage() {
  usePageTitle('Terms of use');
  return (
    <div className="stack terms-page">
      <PageHeader title="Terms of use" subtitle="Short and plain. Please read them before you export duties or sign up for the weekly email." />
      <Card>
        {FULL_TERMS.map((s) => (
          <section key={s.heading} className="terms-section">
            <h2 className="sub">{s.heading}</h2>
            {s.paras.map((p) => <p key={p}>{p}</p>)}
          </section>
        ))}
      </Card>
    </div>
  );
}
