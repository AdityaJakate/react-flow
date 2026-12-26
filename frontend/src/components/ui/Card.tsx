import type { ReactNode } from 'react';

export function Card({ title, actions, children, className, padded = true, id }:
  { title?: ReactNode; actions?: ReactNode; children: ReactNode; className?: string; padded?: boolean; id?: string }) {
  return (
    <section id={id} tabIndex={id ? -1 : undefined} className={['card', className].filter(Boolean).join(' ')}>
      {(title || actions) && (
        <header className="card-head">
          {title && <h2 className="card-title">{title}</h2>}
          {actions && <div className="card-actions">{actions}</div>}
        </header>
      )}
      <div className={padded ? 'card-body' : undefined}>{children}</div>
    </section>
  );
}

export function StatCard({ label, value, hint, tone = 'neutral', onClick }:
  { label: string; value: ReactNode; hint?: string; tone?: 'neutral' | 'blue' | 'amber' | 'green'; onClick?: () => void }) {
  const Tag = onClick ? 'button' : 'div';
  return (
    <Tag className={`stat stat-${tone}`} onClick={onClick} type={onClick ? 'button' : undefined}>
      <span className="stat-label">{label}</span>
      <span className="stat-value">{value}</span>
      {hint && <span className="stat-hint">{hint}</span>}
    </Tag>
  );
}
