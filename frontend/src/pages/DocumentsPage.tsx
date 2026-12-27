import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { fmtDate } from '../api/format';
import type { DocumentSummary } from '../api/types';
import { matchRank } from '../components/AppliesBadge';
import { AppliesBadge, RbiButton, TypeBadge } from '../components/DocBits';
import { STATUS_GROUPS, StatusBadge, statusGroup, statusNoteShown, statusRank, type StatusGroup } from '../components/StatusBadge';
import { Card, DataTable, ErrorState, LinkButton, Loading, PageHeader, type Column } from '../components/ui';
import { useView } from '../features/profile/useView';
import { useScope } from '../features/scope/scope';
import { usePageTitle } from '../hooks/usePageTitle';

export function DocumentsPage() {
  usePageTitle('Documents');
  const view = useView();
  const { hasProfile, mine, link } = useScope();
  const [type, setType] = useState('All');
  const [source, setSource] = useState('All');
  const [status, setStatus] = useState<StatusGroup | 'all'>('all');

  const docs = view.data?.documents ?? NO_DOCS;
  const types = useMemo(() => ['All', ...Array.from(new Set(docs.map((d) => d.type)))], [docs]);
  const sources = useMemo(() => ['All', ...Array.from(new Set(docs.map((d) => d.source).filter((s): s is string => !!s))).sort()], [docs]);
  // Kept stable between renders, so the table filters and sorts again only when the list or a filter changes.
  const rows = useMemo(() => docs.filter((d) => (!mine || d.applies) && (type === 'All' || d.type === type)
    && (source === 'All' || d.source === source) && (status === 'all' || statusGroup(d.statusKind) === status)), [docs, mine, type, source, status]);

  const columns = useMemo<Column<DocumentSummary>[]>(() => [
    { key: 'type', header: 'Type', width: '150px', render: (d) => <TypeBadge type={d.type} />, sortValue: (d) => d.type },
    { key: 'title', header: 'Document', narrow: 'title', render: (d) => (
        <div><Link className="cell-title" to={link(`/documents/${encodeURIComponent(d.code)}`)}>{d.shortTitle ?? d.title}</Link><div className="cell-sub">{d.refNo ?? d.source}</div></div>),
      sortValue: (d) => (d.shortTitle ?? d.title).toLowerCase() },
    { key: 'issued', header: 'Issued', width: '130px', render: (d) => <span className="nowrap">{fmtDate(d.issuedOn)}</span>, sortValue: (d) => d.issuedOn },
    { key: 'status', header: 'Status', width: '190px', render: (d) => (
        <div><StatusBadge status={d.status} statusKind={d.statusKind} />{statusNoteShown(d) && <div className="cell-sub clamp-2">{statusNoteShown(d)}</div>}</div>),
      sortValue: (d) => `${statusRank(d.statusKind)}|${d.status}` },
    ...(hasProfile ? [{ key: 'applies', header: 'For you', width: '170px', render: (d: DocumentSummary) => <AppliesBadge doc={d} />,
      sortValue: matchRank }] : []),
    { key: 'actions', header: '', width: '110px', align: 'right', render: (d) => (
        <div className="cell-actions"><RbiButton url={d.sourceUrl} code={d.code} label="RBI" /></div>) },
  ], [hasProfile, link]);

  if (view.isLoading) return <Loading />;
  if (view.error) return <ErrorState error={view.error} />;

  return (
    <>
      <PageHeader title="Documents" subtitle={mine
        ? 'Master directions, amendments, circulars, drafts and withdrawn texts that apply to you, newest first.'
        : 'Master directions, amendments, circulars, drafts and withdrawn texts, newest first.'}
        actions={<LinkButton to="/crosswalk" icon="search">Where did a circular go?</LinkButton>} />
      <Card padded={false}>
        <DataTable rows={rows} columns={columns} rowKey={(d) => d.code} pageSize={10}
                   initialSort={{ key: 'issued', dir: 'desc' }}
                   searchText={documentSearchText}
                   searchPlaceholder="Search documents"
                   toolbar={<>
                     <label className="inline-select">Type
                       <select value={type} onChange={(e) => setType(e.target.value)}>{types.map((t) => <option key={t}>{t}</option>)}</select></label>
                     <label className="inline-select">Status
                       <select value={status} onChange={(e) => setStatus(e.target.value as StatusGroup | 'all')}>
                         <option value="all">All</option>
                         {Object.entries(STATUS_GROUPS).map(([k, label]) => <option key={k} value={k}>{label}</option>)}
                       </select></label>
                     {sources.length > 1 && <label className="inline-select">RBI list
                       <select value={source} onChange={(e) => setSource(e.target.value)}>{sources.map((s) => <option key={s}>{s}</option>)}</select></label>}
                   </>}
                   emptyText="No documents match." />
      </Card>
    </>
  );
}

const NO_DOCS: DocumentSummary[] = [];
const documentSearchText = (d: DocumentSummary) => `${d.title} ${d.shortTitle ?? ''} ${d.refNo ?? ''} ${d.line ?? ''} ${d.source ?? ''}`;
