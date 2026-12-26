import { Link, useSearchParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import type { FaqSearchItem, SearchHit } from '../api/types';
import { SourceTag } from '../components/SourceTag';
import { faqTarget } from '../features/faqs/faq';
import { Card, EmptyState, ErrorState, Loading, PageHeader } from '../components/ui';
import { paraUrl } from '../features/reader/reader';
import { usePageTitle } from '../hooks/usePageTitle';

/** ts_headline marks matches with <b>; render them safely as text segments. */
export function Snippet({ text }: { text: string }) {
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
  // RBI's FAQs are a group of their own; a failure there leaves the main results alone.
  const faqs = useQuery({ queryKey: ['faq-search', q], queryFn: () => api.faqs(q), enabled: q.length > 0 });
  return (
    <>
      <PageHeader title="Search" subtitle={q ? `Results for "${q}"` : 'Type in the search box above.'} />
      {faqs.data && faqs.data.items.length > 0 && <FaqResults items={faqs.data.items} total={faqs.data.total} />}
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

const RBI_TEXT = { kind: 'RBI_TEXT' } as const;
const OUR_MAPPING = { kind: 'OUR_MAPPING' } as const;

/** RBI's FAQs that match: each question leads to the paragraph it is linked to, else its document, else RBI's page. */
function FaqResults({ items, total }: { items: FaqSearchItem[]; total: number }) {
  return (
    <Card title={`RBI FAQs (${total})`} padded={false}>
      <ul className="rows">
        {items.map((f) => {
          const { href: to, link } = faqTarget(f);
          const external = !link;
          return (
            <li key={f.id} className="row">
              <div className="row-main">
                <div className="row-title">
                  {external
                    ? <a href={to} target="_blank" rel="noopener noreferrer">{f.question}<span className="sr-only"> (opens RBI's website)</span></a>
                    : <Link to={to}>{f.question}</Link>}
                </div>
                <div className="row-meta">
                  <span>{f.faq.title}</span>
                  {/* The question and answer are RBI's own words; a topic match is ours, and says so. */}
                  <SourceTag tag={RBI_TEXT} />
                  {link?.kind === 'our_mapping' && <><SourceTag tag={OUR_MAPPING} /><span className="sr-only">linked by topic</span></>}
                </div>
                {f.snippet && <div className="row-line"><Snippet text={f.snippet} /></div>}
              </div>
            </li>
          );
        })}
      </ul>
    </Card>
  );
}
