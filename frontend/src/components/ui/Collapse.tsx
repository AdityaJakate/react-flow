import { useId, useState, type ReactNode } from 'react';
import { Icon } from './Icon';

export function Collapse({ title, count, actions, defaultOpen = true, children }:
  { title: ReactNode; count?: number; actions?: ReactNode; defaultOpen?: boolean; children: ReactNode }) {
  const [open, setOpen] = useState(defaultOpen);
  const id = useId();
  return (
    <section className={`collapse card ${open ? 'is-open' : ''}`}>
      <header className="card-head">
        <button type="button" className="collapse-toggle" aria-expanded={open} aria-controls={id} onClick={() => setOpen(!open)}>
          <Icon name={open ? 'chevronDown' : 'chevronRight'} />
          <span className="card-title">{title}</span>
          {count != null && <span className="count">{count}</span>}
        </button>
        {actions && <div className="card-actions">{actions}</div>}
      </header>
      {open && <div id={id} className="card-body">{children}</div>}
    </section>
  );
}
