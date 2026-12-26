import { useSearchParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import { ViewButton } from '../components/DocBits';
import { Card, EmptyState, ErrorState, Loading, PageHeader } from '../components/ui';

/** ts_headline marks matches with <b>; render them safely as text segments. */
function Snippet({ text }: { text: string }) {
  const parts = text.split(/(<b>.*?<\/b>)/g);
  return <span>{parts.map((p, i) => (p.startsWith('<b>') ? <mark key={i}>{p.slice(3, -4)}</mark> : <span key={i}>{p}</span>))}</span>;
}

export function SearchPage() {
  const [params] = useSearchParams();
  const q = params.get('q') ?? '';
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
                  <div className="row-title">{h.para ? `Paragraph ${h.para}${h.heading ? `: ${h.heading}` : ''}` : h.documentTitle}</div>
                  {h.para && <div className="row-meta"><span>{h.documentTitle}</span></div>}
                  <div className="row-line"><Snippet text={h.snippet} /></div>
                </div>
                <div className="row-actions"><ViewButton code={h.documentCode} /></div>
              </li>
            ))}
          </ul>
        </Card>
      ))}
    </>
  );
}
