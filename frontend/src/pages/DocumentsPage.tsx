import { useMemo, useState } from 'react';
import { fmtDate } from '../api/format';
import type { DocumentSummary } from '../api/types';
import { AppliesBadge, RbiButton, TypeBadge, ViewButton } from '../components/DocBits';
import { Card, DataTable, ErrorState, Loading, PageHeader, Toggle, type Column } from '../components/ui';
import { useProfile } from '../features/profile/profile';
import { useView } from '../features/profile/useView';

export function DocumentsPage() {
  const { profile } = useProfile();
  const view = useView();
  const hasProfile = !!profile?.entityType;
  const [onlyMine, setOnlyMine] = useState(true);
  const [type, setType] = useState('All');
  const [source, setSource] = useState('All');

  const docs = view.data?.documents ?? [];
  const types = useMemo(() => ['All', ...Array.from(new Set(docs.map((d) => d.type)))], [docs]);
  const sources = useMemo(() => ['All', ...Array.from(new Set(docs.map((d) => d.source).filter((s): s is string => !!s))).sort()], [docs]);
  const rows = docs.filter((d) => (!hasProfile || !onlyMine || d.applies) && (type === 'All' || d.type === type)
    && (source === 'All' || d.source === source));

  const columns: Column<DocumentSummary>[] = [
    { key: 'type', header: 'Type', width: '150px', render: (d) => <TypeBadge type={d.type} />, sortValue: (d) => d.type },
    { key: 'title', header: 'Document', narrow: 'title', render: (d) => (
        <div><div className="cell-title">{d.shortTitle ?? d.title}</div><div className="cell-sub">{d.refNo ?? d.source}</div></div>),
      sortValue: (d) => (d.shortTitle ?? d.title).toLowerCase() },
    { key: 'issued', header: 'Issued', width: '130px', render: (d) => <span className="nowrap">{fmtDate(d.issuedOn)}</span>, sortValue: (d) => d.issuedOn },
    { key: 'status', header: 'Status', width: '170px', render: (d) => <span className="cell-sub">{d.status}</span>, sortValue: (d) => d.status },
    ...(hasProfile ? [{ key: 'applies', header: 'For you', width: '140px', render: (d: DocumentSummary) => <AppliesBadge doc={d} />,
      sortValue: (d: DocumentSummary) => (d.applies ? 0 : 1) }] : []),
    { key: 'actions', header: '', width: '210px', align: 'right', render: (d) => (
        <div className="cell-actions"><RbiButton url={d.sourceUrl} code={d.code} label="RBI" /><ViewButton code={d.code} /></div>) },
  ];

  if (view.isLoading) return <Loading />;
  if (view.error) return <ErrorState error={view.error} />;

  return (
    <>
      <PageHeader title="Documents" subtitle="Master directions, amendments, circulars, drafts and withdrawn texts, newest first."
                  actions={hasProfile && <Toggle checked={onlyMine} onChange={setOnlyMine} label="Show only what applies to me" />} />
      <Card padded={false}>
        <DataTable rows={rows} columns={columns} rowKey={(d) => d.code} pageSize={10}
                   initialSort={{ key: 'issued', dir: 'desc' }}
                   searchText={(d) => `${d.title} ${d.shortTitle ?? ''} ${d.refNo ?? ''} ${d.line ?? ''} ${d.source ?? ''}`}
                   searchPlaceholder="Search documents"
                   toolbar={<>
                     <label className="inline-select">Type
                       <select value={type} onChange={(e) => setType(e.target.value)}>{types.map((t) => <option key={t}>{t}</option>)}</select></label>
                     {sources.length > 1 && <label className="inline-select">RBI list
                       <select value={source} onChange={(e) => setSource(e.target.value)}>{sources.map((s) => <option key={s}>{s}</option>)}</select></label>}
                   </>}
                   emptyText="No documents match." />
      </Card>
    </>
  );
}
