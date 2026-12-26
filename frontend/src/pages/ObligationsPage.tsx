import { useState } from 'react';
import { fmtDate, PRIORITY_ORDER } from '../api/format';
import type { Obligation } from '../api/types';
import { Badge, Card, DataTable, ErrorState, LinkButton, Loading, PageHeader, SidePanel, priorityTone, type Column } from '../components/ui';
import { useProfile } from '../features/profile/profile';
import { useView } from '../features/profile/useView';

export function ObligationsPage() {
  const { profile } = useProfile();
  const view = useView();
  const [pick, setPick] = useState<Obligation>();

  const columns: Column<Obligation>[] = [
    { key: 'prio', header: 'Priority', width: '120px', render: (o) => <Badge tone={priorityTone(o.priority)}>{o.priority}</Badge>,
      sortValue: (o) => PRIORITY_ORDER[o.priority] ?? 9 },
    { key: 'title', narrow: 'title', header: 'What to do', render: (o) => <div><div className="cell-title">{o.title}</div><div className="cell-sub">{o.plain}</div></div>,
      sortValue: (o) => o.title.toLowerCase() },
    { key: 'from', header: 'From', width: '260px', narrow: 'full', render: (o) => <span className="cell-sub">{o.documentTitle}{o.para ? ` · para ${o.para}` : ''}</span>,
      sortValue: (o) => o.documentTitle },
    { key: 'due', header: 'Due', width: '130px', render: (o) => (o.dueOn ? <span className="nowrap">{fmtDate(o.dueOn)}</span> : <span className="muted">Ongoing</span>),
      sortValue: (o) => o.dueOn ?? '9999' },
  ];

  if (view.isLoading) return <Loading />;
  if (view.error) return <ErrorState error={view.error} />;

  return (
    <>
      <PageHeader title="Obligations"
                  subtitle={profile?.entityType ? 'What the documents that apply to you ask you to do.' : 'What the loaded documents ask regulated entities to do. Choose your entity type to narrow this down.'} />
      <Card padded={false}>
        <DataTable rows={view.data!.obligations} columns={columns} rowKey={(o) => o.code} onRowClick={setPick}
                   initialSort={{ key: 'due', dir: 'asc' }} searchText={(o) => `${o.title} ${o.plain ?? ''} ${o.documentTitle}`}
                   searchPlaceholder="Search obligations" emptyText="No obligations for your profile." />
      </Card>
      <SidePanel open={!!pick} title={pick?.title ?? ''} onClose={() => setPick(undefined)}
                 actions={pick && <LinkButton to={`/documents/${pick.documentCode}?tab=obligations`} variant="primary" icon="eye">Open document</LinkButton>}>
        {pick && (
          <dl className="facts">
            <dt>Priority</dt><dd><Badge tone={priorityTone(pick.priority)}>{pick.priority}</Badge></dd>
            <dt>Due</dt><dd>{pick.dueOn ? fmtDate(pick.dueOn) : 'Ongoing'}</dd>
            <dt>From</dt><dd>{pick.documentTitle}{pick.para ? `, paragraph ${pick.para}` : ''}</dd>
            {pick.plain && <><dt>In plain words</dt><dd>{pick.plain}</dd></>}
            {pick.quote && <><dt>The text</dt><dd><blockquote>{pick.quote}</blockquote></dd></>}
            {pick.steps.length > 0 && <><dt>Steps</dt><dd><ol>{pick.steps.map((s) => <li key={s}>{s}</li>)}</ol></dd></>}
          </dl>
        )}
      </SidePanel>
    </>
  );
}
