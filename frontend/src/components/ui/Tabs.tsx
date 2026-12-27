import { useId, useRef, type KeyboardEvent, type ReactNode } from 'react';
import type { IconName } from './Icon';
import { Icon } from './Icon';
import { rovingIndex, type Orientation } from './roving';

export type TabItem = { id: string; label: string; icon?: IconName; count?: number };

const tabId = (group: string, id: string) => `${group}-tab-${id}`;
const panelId = (group: string, id: string) => `${group}-panel-${id}`;

/** Moves focus, and the choice, with the arrow keys; one tab stop for the whole group. */
function useRoving<T>(items: T[], selected: number, choose: (item: T) => void, orientation: Orientation) {
  const refs = useRef<(HTMLButtonElement | null)[]>([]);
  const onKeyDown = (e: KeyboardEvent, i: number) => {
    const n = rovingIndex(e.key, i, items.length, orientation);
    if (n === undefined) return;
    e.preventDefault();
    choose(items[n]);
    refs.current[n]?.focus();
  };
  const props = (i: number) => ({
    ref: (el: HTMLButtonElement | null) => { refs.current[i] = el; },
    tabIndex: i === (selected < 0 ? 0 : selected) ? 0 : -1,
    onKeyDown: (e: KeyboardEvent) => onKeyDown(e, i),
  });
  return props;
}

/**
 * A row of tabs. Give the same `id` to the TabPanel that shows the active tab,
 * so screen readers can tell which tab the panel belongs to.
 */
export function Tabs({ id, items, active, onChange, right, label }:
  { id: string; items: TabItem[]; active: string; onChange: (id: string) => void; right?: ReactNode; label?: string }) {
  const roving = useRoving(items, items.findIndex((t) => t.id === active), (t) => onChange(t.id), 'horizontal');
  const list = (
    <div className="tabs" role="tablist" aria-label={label}>
      {items.map((t, i) => (
        <button key={t.id} role="tab" type="button" id={tabId(id, t.id)} aria-selected={t.id === active}
                // Only the active tab's panel is on the page, so only that tab points at one.
                aria-controls={t.id === active ? panelId(id, t.id) : undefined}
                className={`tab ${t.id === active ? 'is-active' : ''}`} onClick={() => onChange(t.id)} {...roving(i)}>
          {t.icon && <Icon name={t.icon} size={14} />}
          <span>{t.label}</span>
          {t.count != null && <span className="count">{t.count}</span>}
        </button>
      ))}
    </div>
  );
  return right ? <div className="tabs-bar">{list}<div className="tabs-right">{right}</div></div> : list;
}

/** `busy`: what the panel shows is being replaced; it stays on the page until the new one arrives. */
export function TabPanel({ tabsId, active, children, className = 'tab-body', busy }:
  { tabsId: string; active: string; children: ReactNode; className?: string; busy?: boolean }) {
  return (
    <div role="tabpanel" id={panelId(tabsId, active)} aria-labelledby={tabId(tabsId, active)} tabIndex={0} className={className}
         aria-busy={busy || undefined}>
      {children}
    </div>
  );
}

/** Radio buttons in a row. With `showLabel` the group's name is also written before it, for sighted readers. */
export function Segmented<T extends string>({ options, value, onChange, label, showLabel }:
  { options: { value: T; label: string }[]; value: T; onChange: (v: T) => void; label: string; showLabel?: boolean }) {
  const roving = useRoving(options, options.findIndex((o) => o.value === value), (o) => onChange(o.value), 'both');
  const group = (
    <div className="segmented" role="radiogroup" aria-label={label}>
      {options.map((o, i) => (
        <button key={o.value} type="button" role="radio" aria-checked={o.value === value}
                className={o.value === value ? 'is-active' : ''} onClick={() => onChange(o.value)} {...roving(i)}>{o.label}</button>
      ))}
    </div>
  );
  return showLabel ? <div className="segmented-field"><span className="segmented-label" aria-hidden>{label}</span>{group}</div> : group;
}

/** A switch. With `hint`, a line under it says more, and is read out with the switch. */
export function Toggle({ checked, onChange, label, hint }: { checked: boolean; onChange: (v: boolean) => void; label: string; hint?: string }) {
  const hintId = useId();
  const toggle = (
    <label className="toggle">
      <input type="checkbox" role="switch" checked={checked} onChange={(e) => onChange(e.target.checked)}
             aria-describedby={hint ? hintId : undefined} />
      <span className="toggle-track" aria-hidden><span className="toggle-thumb" /></span>
      <span>{label}</span>
    </label>
  );
  return hint ? <div className="toggle-field">{toggle}<span className="toggle-hint small muted" id={hintId}>{hint}</span></div> : toggle;
}
