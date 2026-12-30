import { useId, type ReactNode } from 'react';
import { Link, type To } from 'react-router-dom';

export function Card({ title, actions, children, className, padded = true, id, level = 2 }:
  { title?: ReactNode; actions?: ReactNode; children: ReactNode; className?: string; padded?: boolean; id?: string;
    /** The title's heading level in the page's outline. */
    level?: 2 | 3 }) {
  // A titled card is a named region, so screen readers can list and jump to it.
  const headingId = useId();
  const Heading = level === 3 ? 'h3' : 'h2';
  return (
    <section id={id} tabIndex={id ? -1 : undefined} className={['card', className].filter(Boolean).join(' ')}
             aria-labelledby={title ? headingId : undefined}>
      {(title || actions) && (
        <header className="card-head">
          {title && <Heading className="card-title" id={headingId}>{title}</Heading>}
          {actions && <div className="card-actions">{actions}</div>}
        </header>
      )}
      <div className={padded ? 'card-body' : undefined}>{children}</div>
    </section>
  );
}

/** A figure with its label. With `to` the whole card is a link to the list behind the figure. */
export function StatCard({ label, value, hint, more, tone = 'neutral', to }:
  { label: string; value: ReactNode; hint?: string;
    /** A second line under the hint. */
    more?: ReactNode;
    tone?: 'neutral' | 'blue' | 'amber' | 'green'; to?: To }) {
  const inner = (<>
    <span className="stat-label">{label}</span>
    <span className="stat-value">{value}</span>
    {hint && <span className="stat-hint">{hint}</span>}
    {more && <span className="stat-hint">{more}</span>}
  </>);
  return to ? <Link className={`stat stat-${tone} stat-link`} to={to}>{inner}</Link> : <div className={`stat stat-${tone}`}>{inner}</div>;
}
