import { useRef, useState, type KeyboardEvent } from 'react';
import type { ReviewItem } from '../../api/admin';
import { SourceTag } from '../../components/SourceTag';
import { Badge } from '../../components/ui';
import { rovingIndex } from '../../components/ui/roving';
import { reviewSourceTag } from './review';

export const queueRowId = (code: string) => `queue-${code}`;

/**
 * The duties waiting for a check, one button each. One tab stop for the list: the arrow keys move between rows and
 * Enter opens one. The open row is marked with aria-current.
 */
export function ReviewQueueList({ items, current, onOpen }: { items: ReviewItem[]; current?: string; onOpen: (code: string) => void }) {
  const refs = useRef<(HTMLButtonElement | null)[]>([]);
  const [focused, setFocused] = useState<string>();
  const stop = Math.max(0, items.findIndex((x) => x.code === (focused ?? current)));
  const onKeyDown = (e: KeyboardEvent, i: number) => {
    if (e.key !== 'ArrowDown' && e.key !== 'ArrowUp' && e.key !== 'Home' && e.key !== 'End') return;
    const n = rovingIndex(e.key, i, items.length, 'both');
    if (n === undefined) return;
    e.preventDefault();
    setFocused(items[n].code);
    refs.current[n]?.focus();
  };
  return (
    <ul className="review-queue-list" aria-label="Duties to check">
      {items.map((x, i) => (
        <li key={x.code}>
          <button ref={(el) => { refs.current[i] = el; }} id={queueRowId(x.code)} type="button" className="queue-row"
                  tabIndex={i === stop ? 0 : -1} aria-current={x.code === current ? 'true' : undefined}
                  onClick={() => onOpen(x.code)} onKeyDown={(e) => onKeyDown(e, i)} onFocus={() => setFocused(x.code)}>
            <span className="queue-title">{x.title}</span>
            <span className="small muted">{x.documentTitle}{x.para ? ` · para ${x.para}` : ''}</span>
            <span className="row-meta">
              <SourceTag tag={reviewSourceTag(x)} />
              {x.reportsTotal > 0 && <Badge tone="amber">{x.reportsTotal === 1 ? '1 report' : `${x.reportsTotal} reports`}</Badge>}
            </span>
          </button>
        </li>
      ))}
    </ul>
  );
}
