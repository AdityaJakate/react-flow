import { useId, useState, type ReactNode } from 'react';
import { Icon } from './Icon';

export type CollapseProps = {
  title: ReactNode; count?: number; actions?: ReactNode; children: ReactNode;
  /** Open at first, when the parent doesn't control it. */
  defaultOpen?: boolean;
  /** Give both to control it from outside (open all, open the chapter a link points to). */
  open?: boolean; onOpenChange?: (open: boolean) => void;
  /** id for the heading, so a link or a table of contents can move the keyboard to it. */
  headingId?: string;
  /** The heading level in the page's outline. */
  level?: 2 | 3;
  className?: string;
};

/** A card whose body opens and closes from its heading. */
export function Collapse({ title, count, actions, defaultOpen = true, open: controlled, onOpenChange, headingId, level = 2, className, children }: CollapseProps) {
  const [own, setOwn] = useState(defaultOpen);
  const open = controlled ?? own;
  const toggle = () => { if (controlled === undefined) setOwn(!open); onOpenChange?.(!open); };
  const id = useId();
  const ownHeadingId = useId();
  const hid = headingId ?? ownHeadingId;
  const Heading = level === 3 ? 'h3' : 'h2';
  return (
    <section className={['collapse card', open && 'is-open', className].filter(Boolean).join(' ')} aria-labelledby={hid}>
      <header className="card-head">
        <Heading className="collapse-heading" id={hid} tabIndex={headingId ? -1 : undefined}>
          <button type="button" className="collapse-toggle" aria-expanded={open} aria-controls={id} onClick={toggle}>
            <Icon name={open ? 'chevronDown' : 'chevronRight'} />
            <span className="card-title">{title}</span>
            {count != null && <span className="count">{count}</span>}
          </button>
        </Heading>
        {actions && <div className="card-actions">{actions}</div>}
      </header>
      {open && <div id={id} className="card-body">{children}</div>}
    </section>
  );
}
