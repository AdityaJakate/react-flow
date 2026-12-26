import { Link, useSearchParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import type { SearchHit } from '../api/types';
import { Card, EmptyState, ErrorState, Loading, PageHeader } from '../components/ui';
import { paraUrl } from '../features/reader/reader';
import { usePageTitle } from '../hooks/usePageTitle';

/** ts_headline marks matches with <b>; render them safely as text segments. */
function Snippet({ text }: { text: string }) {
  const parts = text.split(/(<b>.*?<\/b>)/g);
  return <span>{parts.map((p, i) => (p.startsWith('<b>') ? <mark key={i}>{p.slice(3, -4)}</mark> : <span key={i}>{p}</span>))}</span>;
}

/** Where a hit leads: the paragraph itself in the full text, or the document when the hit names none. */
export function hitPath(h: Pick<SearchHit, 'documentCode' | 'para'>): string {
  return h.para ? paraUrl('', h.documentCode, h.para) : `/documents/${encodeURIComponent(h.documentCode)}`;
}

export function SearchPage() {
  const [params] = useSearchParams();
  const q = params.get('q') ?? '';
  usePageTitle(q ? `Search: ${q}` : 'Search');
  const res = useQuery({ queryKey: ['search', q], queryFn: () => api.search(q), enabled: q.length > 0 });
  return (
    <>
      <PageHeader title="Search" subtitle={q ? `Results for "${q}"` : 'Type in the search box above.'} />
      {res.isLoading && <Loading />}
      {res.error && <ErrorState error={res.error} />}
      {res.data && (res.data.length === 0 ? <EmptyState icon="search" title="Nothing matched" /> : (
        <Card padded={false}>
          <ul className="rows">
            {res.data.map((h, i) => (
              <li key={i} className="row">
                <div className="row-main">
                  <div className="row-title"><Link to={hitPath(h)}>{h.para ? `Paragraph ${h.para}${h.heading ? `: ${h.heading}` : ''}` : h.documentTitle}</Link></div>
                  {h.para && <div className="row-meta"><span>{h.documentTitle}</span></div>}
                  <div className="row-line"><Snippet text={h.snippet} /></div>
                </div>
              </li>
            ))}
          </ul>
        </Card>
      ))}
    </>
  );
}
