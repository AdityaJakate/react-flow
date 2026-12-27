import { useState } from 'react';
import { fmtDate, lakh } from '../api/format';
import type { Penalty } from '../api/types';
import { Card, DataTable, ErrorState, LinkButton, Loading, PageHeader, SidePanel, TextButton, type Column } from '../components/ui';
import { useView } from '../features/profile/useView';
import { usePageTitle } from '../hooks/usePageTitle';

export function PenaltiesPage() {
  usePageTitle('Penalties');
  const view = useView();
  const [pick, setPick] = useState<Penalty>();

  const columns: Column<Penalty>[] = [
    { key: 'date', header: 'Order date', width: '140px', render: (p) => <span className="nowrap">{fmtDate(p.orderDate)}</span>, sortValue: (p) => p.orderDate },
    { key: 'who', narrow: 'title', header: 'Entity', width: '230px', render: (p) => <TextButton className="cell-title" onClick={() => setPick(p)}>{p.entityName}</TextButton>, sortValue: (p) => p.entityName },
    { key: 'amt', header: 'Penalty', width: '130px', align: 'right', render: (p) => <span className="cell-title">{lakh(p.amountLakh)}</span>, sortValue: (p) => p.amountLakh },
    { key: 'found', narrow: 'full', header: 'What RBI found', render: (p) => <span className="cell-sub">{p.finding}</span> },
    { key: 'rule', narrow: 'full', header: 'Rule', width: '190px', render: (p) => <span className="cell-sub">{p.documentTitle ? `${p.documentTitle}${p.para ? ` · ${p.para}` : ''}` : 'Paragraph not mapped'}</span> },
  ];

  if (view.isLoading) return <Loading />;
  if (view.error) return <ErrorState error={view.error} />;

  return (
    <>
      <PageHeader title="Penalties" subtitle="Monetary penalties RBI published, with the rule each one was imposed under where it's known." />
      <Card padded={false}>
        <DataTable rows={view.data!.penalties} columns={columns} rowKey={(p) => p.code} onRowClick={setPick}
                   initialSort={{ key: 'date', dir: 'desc' }} searchText={(p) => `${p.entityName} ${p.finding ?? ''}`}
                   searchPlaceholder="Search penalties" />
      </Card>
      <SidePanel open={!!pick} title={pick?.entityName ?? ''} onClose={() => setPick(undefined)}
                 actions={pick && <>
                   {pick.pressUrl && <LinkButton to={pick.pressUrl} icon="external">RBI press release</LinkButton>}
                   {pick.documentCode && <LinkButton to={`/documents/${pick.documentCode}?tab=penalties`} variant="primary" icon="eye">Open the rule</LinkButton>}
                 </>}>
        {pick && (
          <dl className="facts">
            <dt>Penalty</dt><dd>{lakh(pick.amountLakh)}</dd>
            <dt>Order date</dt><dd>{fmtDate(pick.orderDate)}{pick.pressDate ? `, published ${fmtDate(pick.pressDate)}` : ''}</dd>
            <dt>What RBI found</dt><dd>{pick.finding}</dd>
            {pick.ruleNote && <><dt>The rule</dt><dd>{pick.ruleNote}</dd></>}
            {pick.steps.length > 0 && <><dt>How to avoid it</dt><dd><ol>{pick.steps.map((s) => <li key={s}>{s}</li>)}</ol></dd></>}
          </dl>
        )}
      </SidePanel>
    </>
  );
}
