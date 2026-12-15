import { useEffect, type ReactNode } from 'react';
import { Icon } from './Icon';

/** A right-hand detail panel for the row a user picked in a list. */
export function SidePanel({ open, title, onClose, children, actions }:
  { open: boolean; title: ReactNode; onClose: () => void; children: ReactNode; actions?: ReactNode }) {
  useEffect(() => {
    if (!open) return;
    const h = (e: KeyboardEvent) => e.key === 'Escape' && onClose();
    window.addEventListener('keydown', h);
    return () => window.removeEventListener('keydown', h);
  }, [open, onClose]);
  if (!open) return null;
  return (
    <>
      <div className="panel-backdrop" onClick={onClose} />
      <aside className="panel" role="dialog" aria-modal="true" aria-label={typeof title === 'string' ? title : 'Details'}>
        <header className="panel-head">
          <h2>{title}</h2>
          <button type="button" className="btn btn-ghost btn-sm" onClick={onClose} aria-label="Close"><Icon name="x" /></button>
        </header>
        <div className="panel-body">{children}</div>
        {actions && <footer className="panel-foot">{actions}</footer>}
      </aside>
    </>
  );
}
