import { whereCited } from '../../api/format';
import { useRef, useState, type KeyboardEvent } from 'react';
import type { ReviewItem, ReviewState } from '../../api/admin';
import { SourceTag } from '../../components/SourceTag';
import { Badge } from '../../components/ui';
import { rovingIndex } from '../../components/ui/roving';
import { reportBadge, reviewSourceTag, reviewedLine } from './review';
import { aiCheckChip, riskChips } from './verdicts';

export const queueRowId = (code: string) => `queue-${code}`;

/**
 * The duties to check, or those reviewed, or (in document mode) all of one document's lines, one button each, with the server's risk reasons and the checks as chips. One tab stop for the list: the arrow keys move between rows and
 * Enter opens one. The open row is marked with aria-current.
 */
export function ReviewQueueList({ items, state, document = false, current, onOpen }:
  { items: ReviewItem[]; state: ReviewState; document?: boolean; current?: string; onOpen: (code: string) => void }) {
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
    <ul className="review-queue-list" aria-label={document ? "This document's duties" : state === 'reviewed' ? 'Reviewed duties' : 'Duties to check'}>
      {items.map((x, i) => {
        const badge = reportBadge(x);
        const chips = riskChips(x).filter((c) => c.key !== 'open_report' || !badge);
        const checker = x.aiCheck && x.aiCheck.verdict !== 'supports' ? aiCheckChip(x.aiCheck) : undefined;
        return (
          <li key={x.code}>
            <button ref={(el) => { refs.current[i] = el; }} id={queueRowId(x.code)} type="button" className="queue-row"
                    tabIndex={i === stop ? 0 : -1} aria-current={x.code === current ? 'true' : undefined}
                    onClick={() => onOpen(x.code)} onKeyDown={(e) => onKeyDown(e, i)} onFocus={() => setFocused(x.code)}>
              <span className="queue-title">{x.title}</span>
              <span className="small muted">{x.documentTitle}{whereCited(x.address, x.para) ? ` · ${whereCited(x.address, x.para)}` : ''}</span>
              <span className="row-meta">
                <SourceTag tag={reviewSourceTag(x)} />
                {badge && <Badge tone={badge.tone}>{badge.text}</Badge>}
              </span>
              {(chips.length > 0 || checker) && (
                <span className="row-meta risk-chips">
                  {chips.map((c) => <Badge key={c.key} tone={c.tone}>{c.text}</Badge>)}
                  {checker && !chips.some((c) => c.key.startsWith('ai_checker')) && <Badge tone={checker.tone}>{checker.text}</Badge>}
                </span>
              )}
              {(document ? x.reviewState === 'reviewed' && x.secondCheck?.state !== 'pending' : state === 'reviewed') && <span className="row-meta">{reviewedLine(x)}</span>}
            </button>
          </li>
        );
      })}
    </ul>
  );
}
