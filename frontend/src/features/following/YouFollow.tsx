import { useMemo } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import type { DocumentSummary, Obligation } from '../../api/types';
import { SourceTag } from '../../components/SourceTag';
import { Card } from '../../components/ui';
import { useWatchlist } from '../../hooks/useWatchlist';
import { sinceDate, sinceInstant, type Since } from '../overview/overview';
import { followLink, followedNews, matchedOnText, rowWhen, youFollowIntro, type FollowNews } from './following';

/** Rows shown under each followed item before "and N more". */
export const FOLLOW_ROWS_SHOWN = 3;

/** One followed item that has news: its label, its newest rows, and a link to the rest. */
function FollowedItem({ news }: { news: FollowNews }) {
  const { item, rows } = news;
  const matched = matchedOnText(item);
  const more = rows.length - FOLLOW_ROWS_SHOWN;
  return (
    <div className="followed">
      <h3 className="followed-title">{item.label}</h3>
      <ul className="rows compact">
        {rows.slice(0, FOLLOW_ROWS_SHOWN).map((r) => (
          <li key={r.key} className="row">
            <div className="row-main">
              <div className="row-title">{rowWhen(r)}: <Link to={r.to}>{r.title}</Link></div>
              {matched && <div className="row-meta"><span>Matched on: {matched}</span><SourceTag tag={{ kind: 'OUR_MAPPING' }} /></div>}
            </div>
          </li>
        ))}
      </ul>
      {more > 0 && <p className="small list-more"><Link to={followLink(item)}>and {more} more</Link></p>}
    </div>
  );
}

/**
 * "You follow" on Overview: what changed since the last visit for each followed document and theme, from the
 * site-wide change feed (asked for every document, so a followed document counts whatever the scope) and the page's
 * duties and new documents. Shown only once something is followed.
 */
export function YouFollowSection({ since, newDocs, obligations }: { since: Since; newDocs: DocumentSummary[]; obligations: Obligation[] }) {
  const { items } = useWatchlist();
  const from = sinceInstant(since);
  const changes = useQuery({ queryKey: ['changes', from, undefined], queryFn: () => api.changes(from), staleTime: 300_000,
    enabled: items.length > 0 });
  const news = useMemo(() => followedNews(items, { changes: changes.data ?? [], newDocs, obligations }),
    [items, changes.data, newDocs, obligations]);
  if (items.length === 0) return null;
  return (
    <Card id="you-follow" title="You follow" actions={<Link to="/following">Manage what you follow</Link>}>
      {changes.isLoading ? <p className="small muted" role="status">Checking what changed…</p> : (
        <>
          <p className="muted">{youFollowIntro(news, sinceDate(since))}</p>
          {changes.error && <p className="small muted">Register changes couldn't be loaded. Try again in a minute.</p>}
          {news.filter((n) => n.rows.length > 0).map((n) => <FollowedItem key={`${n.item.kind}-${n.item.value}`} news={n} />)}
        </>
      )}
    </Card>
  );
}
