import { Link } from 'react-router-dom';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import { adminApi, type ActivityReport, type DocumentClicks } from '../../api/admin';
import { READER_TABS, TypeBadge } from '../../components/DocBits';
import { Card, DataTable, EmptyState, ErrorState, Loading, Segmented, StatCard, type Column } from '../../components/ui';
import { EntityTypeCard } from '../../features/activity/EntityTypeCard';
import { NOT_PICKED, NOT_PICKED_NAME, audience, periodLabel, type Audience } from '../../features/activity/audience';
import { DigestAdminCard } from '../../features/digest/DigestAdminCard';
import { usePageTitle } from '../../hooks/usePageTitle';
import { useUrlState } from '../../hooks/useUrlState';

// Worded as the By entity type table words its periods.
const PERIODS = [1, 7, 30, 90, 365, 0].map((d) => ({ value: String(d), label: periodLabel(d) }));
const DEFAULT_DAYS = '7';
const DOCUMENTS_ID = 'activity-documents';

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

/**
 * What people read: totals per document and tab for a period (0 days is all time), for everyone or one entity type,
 * and every period by entity type. Period and filter live in the address, so a filtered view can be shared.
 */
export function AdminActivityPage() {
  usePageTitle('What people read');
  const { get, set } = useUrlState();
  const days = PERIODS.some((p) => p.value === get('days')) ? get('days')! : DEFAULT_DAYS;
  const asked = get('entityType');
  const meta = useQuery({ queryKey: ['meta'], queryFn: api.meta, staleTime: 3600_000 });
  // An entity type the site doesn't have, say from an old link, is ignored: the page shows every type.
  const known = !asked || asked === NOT_PICKED || !!meta.data?.entityTypes.some((t) => t.code === asked);
  const entityType = known ? asked : undefined;
  const waitForTypes = !known && meta.isPending;
  const who = audience(entityType, meta.data?.entityTypes.find((t) => t.code === entityType)?.name);
  // The last report stays up while the next loads, so the Documents card is there to take focus from the table below.
  const q = useQuery({ queryKey: ['activity', days, entityType], queryFn: () => adminApi.activity(Number(days), entityType),
                       placeholderData: keepPreviousData, enabled: !waitForTypes });
  const documents = q.data?.documents ?? [];

  const pickType = (value: string) => {
    set({ entityType: value });
    setTimeout(() => document.getElementById(DOCUMENTS_ID)?.focus(), 0);
  };

  return (
    <div className="stack">
      <div className="activity-controls">
        <Segmented label="Period" options={PERIODS} value={days} onChange={(v) => set({ days: v === DEFAULT_DAYS ? undefined : v })} />
        <label className="inline-select">Entity type
          <select value={entityType ?? ''} onChange={(e) => set({ entityType: e.target.value })}>
            <option value="">All entity types</option>
            {meta.data?.entityTypes.map((t) => <option key={t.code} value={t.code}>{t.name}</option>)}
            <option value={NOT_PICKED}>{NOT_PICKED_NAME}</option>
          </select></label>
      </div>
      {who.note && <p className="muted small">{who.note}</p>}
      {q.isPending ? <Loading /> : q.error ? <ErrorState error={q.error} />
        : documents.length === 0 ? <Card><EmptyState icon="eye" title={who.empty} /></Card>
        : <Summary documents={documents} who={who} />}
      <EntityTypeCard onPick={pickType} />
      {documents.length > 0 && <Tables report={q.data!} />}
      <p className="muted small">A person is counted once per document per day on each browser. Editors' own clicks aren't counted. Tabs count presses only, and Full document opens by itself.</p>
      <DigestAdminCard />
    </div>
  );
}

function Summary({ documents, who }: { documents: DocumentClicks[]; who: Audience }) {
  const top = documents.reduce((a, b) => (b.people > a.people ? b : a));
  return (
    <>
      {top.people > 0 && (
        <p className="callout callout-blue callout-lead">{who.mostRead}: {top.title}, opened by {top.people === 1 ? '1 person' : `${num(top.people)} people`}</p>
      )}
      <div className="stats">
        <StatCard label="Documents opened" value={num(documents.filter((d) => d.opens > 0).length)} tone="blue" />
        <StatCard label="Total opens" value={total(documents, 'opens')} tone="green" />
        <StatCard label="Clicks to RBI's website" value={total(documents, 'rbiClicks')} tone="amber" />
      </div>
    </>
  );
}

function Tables({ report: { documents, tabs } }: { report: ActivityReport }) {
  return (
    <div className="split split-side">
      <Card title="Documents" padded={false} id={DOCUMENTS_ID}>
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
  );
}
