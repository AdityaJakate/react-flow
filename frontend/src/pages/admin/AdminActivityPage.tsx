import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { adminApi, type ActivityReport, type DocumentClicks } from '../../api/admin';
import { READER_TABS, TypeBadge } from '../../components/DocBits';
import { Card, DataTable, EmptyState, ErrorState, Loading, Segmented, StatCard, type Column } from '../../components/ui';
import { DigestAdminCard } from '../../features/digest/DigestAdminCard';

const PERIODS = [
  { value: '1', label: 'Today' }, { value: '7', label: '1 week' }, { value: '30', label: '1 month' },
  { value: '90', label: '3 months' }, { value: '365', label: '1 year' },
];

const num = (n: number) => n.toLocaleString('en-IN');
const total = (docs: DocumentClicks[], key: 'opens' | 'rbiClicks') => num(docs.reduce((sum, d) => sum + d[key], 0));

const COLUMNS: Column<DocumentClicks>[] = [
  { key: 'title', header: 'Document', narrow: 'title', sortValue: (d) => d.title.toLowerCase(),
    render: (d) => <Link to={`/documents/${d.documentCode}`} className="cell-title">{d.title}</Link> },
  // A deleted document keeps its totals but no longer has a type.
  { key: 'type', header: 'Type', width: '150px', render: (d) => d.type && <TypeBadge type={d.type} />, sortValue: (d) => d.type },
  { key: 'people', header: 'People', width: '110px', align: 'right', render: (d) => <strong>{num(d.people)}</strong>, sortValue: (d) => d.people },
  { key: 'opens', header: 'Opens', width: '110px', align: 'right', render: (d) => num(d.opens), sortValue: (d) => d.opens },
  { key: 'rbi', header: 'RBI clicks', width: '130px', align: 'right', render: (d) => num(d.rbiClicks), sortValue: (d) => d.rbiClicks },
];

export function AdminActivityPage() {
  const [days, setDays] = useState('7');
  const q = useQuery({ queryKey: ['activity', days], queryFn: () => adminApi.activity(Number(days)) });
  return (
    <div className="stack">
      <Segmented label="Period" options={PERIODS} value={days} onChange={setDays} />
      {q.isLoading ? <Loading /> : q.error ? <ErrorState error={q.error} /> : <Report report={q.data!} />}
      <p className="muted small">A person is counted once per document per day on each browser. Editors' own clicks aren't counted. Tabs count presses only, and Full document opens by itself.</p>
      <DigestAdminCard />
    </div>
  );
}

function Report({ report: { documents, tabs } }: { report: ActivityReport }) {
  if (documents.length === 0) return <Card><EmptyState icon="eye" title="Nobody opened a document in this period." /></Card>;
  const top = documents.reduce((a, b) => (b.people > a.people ? b : a));
  return (
    <>
      {top.people > 0 && (
        <p className="callout callout-blue callout-lead">Most read: {top.title}, opened by {top.people === 1 ? '1 person' : `${num(top.people)} people`}</p>
      )}
      <div className="stats">
        <StatCard label="Documents opened" value={num(documents.filter((d) => d.opens > 0).length)} tone="blue" />
        <StatCard label="Total opens" value={total(documents, 'opens')} tone="green" />
        <StatCard label="Clicks to RBI's website" value={total(documents, 'rbiClicks')} tone="amber" />
      </div>
      <div className="split split-side">
        <Card title="Documents" padded={false}>
          <DataTable rows={documents} columns={COLUMNS} rowKey={(d) => d.documentCode} initialSort={{ key: 'people', dir: 'desc' }}
                     searchText={(d) => `${d.title} ${d.type ?? ''}`} searchPlaceholder="Search documents" emptyText="No documents match." />
        </Card>
        <Card title="Tabs used">
          {tabs.length === 0 ? <p className="muted">No tabs were pressed in this period.</p> : (
            <ul className="rows compact">
              {[...tabs].sort((a, b) => b.clicks - a.clicks).map((t) => (
                <li key={t.tab} className="row"><span className="row-main">{READER_TABS[t.tab as keyof typeof READER_TABS] ?? t.tab}</span><strong>{num(t.clicks)}</strong></li>
              ))}
            </ul>
          )}
        </Card>
      </div>
    </>
  );
}
