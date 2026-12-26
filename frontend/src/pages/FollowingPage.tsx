import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { fmtInstant } from '../api/format';
import { Badge, Button, Card, EmptyState, PageHeader, TextButton, useAnnounce } from '../components/ui';
import { BLOCKED_TEXT, KIND_LABELS, PRIVACY_TEXT, followLink, sameTarget, type FollowItem } from '../features/following/following';
import { usePageTitle } from '../hooks/usePageTitle';
import { useWatchlist } from '../hooks/useWatchlist';

/** What this browser follows, with a way to stop following each one and to undo that. */
export function FollowingPage() {
  usePageTitle('Following');
  const list = useWatchlist();
  const announce = useAnnounce();
  // Removed rows stay in place, saying so, until the page is left, so Undo has somewhere to be.
  const [removed, setRemoved] = useState<FollowItem[]>([]);
  const [undoFor, setUndoFor] = useState<FollowItem>();
  const undo = useRef<HTMLButtonElement>(null);
  useEffect(() => { if (undoFor) undo.current?.focus(); }, [undoFor]);

  const rows = [...list.items, ...removed.filter((r) => !list.items.some((i) => sameTarget(i, r)))]
    .sort((a, b) => b.since.localeCompare(a.since));
  const stop = (item: FollowItem) => {
    list.unfollow(item);
    setRemoved((r) => [...r, item]);
    setUndoFor(item);
    announce(`Stopped following ${item.label}.`);
  };
  const putBack = (item: FollowItem) => {
    list.restore(item);
    setRemoved((r) => r.filter((x) => !sameTarget(x, item)));
    setUndoFor(undefined);
    announce(`Following ${item.label} again.`);
  };

  return (
    <>
      <PageHeader title="Following" subtitle={PRIVACY_TEXT} />
      {!list.available ? <div className="banner">{BLOCKED_TEXT}</div> : rows.length === 0 ? (
        <Card>
          <EmptyState icon="bookmark" title="You don't follow anything yet">
            Use Follow on a document, or on a duty type or search in the register. What you follow shows on Overview.
          </EmptyState>
        </Card>
      ) : (
        <Card padded={false}>
          <ul className="rows following-list">
            {rows.map((item) => {
              const gone = !list.isFollowing(item);
              return (
                <li key={`${item.kind}-${item.value}`} className="row">
                  {gone ? (
                    <div className="row-main">
                      <p className="row-line">Stopped following {item.label}.{' '}
                        <TextButton ref={undoFor && sameTarget(undoFor, item) ? undo : undefined} onClick={() => putBack(item)}>Undo</TextButton>
                      </p>
                    </div>
                  ) : (
                    <>
                      <div className="row-main">
                        <div className="row-meta"><Badge>{KIND_LABELS[item.kind]}</Badge></div>
                        <div className="row-title"><Link to={followLink(item)}>{item.label}</Link></div>
                        <div className="row-meta"><span>Following since {fmtInstant(item.since)}</span></div>
                      </div>
                      <div className="row-actions">
                        <Button size="sm" aria-label={`Stop following ${item.label}`} onClick={() => stop(item)}>Stop following</Button>
                      </div>
                    </>
                  )}
                </li>
              );
            })}
          </ul>
        </Card>
      )}
    </>
  );
}
