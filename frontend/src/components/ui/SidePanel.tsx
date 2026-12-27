import { useEffect, useRef, type KeyboardEvent, type ReactNode } from 'react';
import { Icon } from './Icon';
import { focusableIn } from './roving';

/** Keeps Tab and Shift+Tab inside the element, going round from the last control to the first. */
function trapTab(e: KeyboardEvent<HTMLElement>) {
  if (e.key !== 'Tab') return;
  const items = focusableIn(e.currentTarget);
  if (items.length === 0) return;
  const first = items[0], last = items[items.length - 1];
  const inside = e.currentTarget.contains(document.activeElement);
  if (e.shiftKey && (document.activeElement === first || !inside)) { e.preventDefault(); last.focus(); }
  else if (!e.shiftKey && (document.activeElement === last || !inside)) { e.preventDefault(); first.focus(); }
}

/** A right-hand detail panel for the row a user picked in a list. Escape closes it; the keyboard stays inside while it is open. */
export function SidePanel({ open, title, onClose, children, actions }:
  { open: boolean; title: ReactNode; onClose: () => void; children: ReactNode; actions?: ReactNode }) {
  useEffect(() => {
    if (!open) return;
    const h = (e: globalThis.KeyboardEvent) => e.key === 'Escape' && onClose();
    window.addEventListener('keydown', h);
    return () => window.removeEventListener('keydown', h);
  }, [open, onClose]);
  // Move the keyboard into the panel, and back to where it was when it closes.
  const close = useRef<HTMLButtonElement>(null);
  useEffect(() => {
    if (!open) return;
    const before = document.activeElement as HTMLElement | null;
    close.current?.focus();
    return () => before?.focus();
  }, [open]);
  if (!open) return null;
  return (
    <>
      <div className="panel-backdrop" onClick={onClose} />
      <aside className="panel" role="dialog" aria-modal="true" aria-label={typeof title === 'string' ? title : 'Details'} onKeyDown={trapTab}>
        <header className="panel-head">
          <h2>{title}</h2>
          <button ref={close} type="button" className="btn btn-ghost btn-sm" onClick={onClose} aria-label="Close"><Icon name="x" /></button>
        </header>
        <div className="panel-body">{children}</div>
        {actions && <footer className="panel-foot">{actions}</footer>}
      </aside>
    </>
  );
}
