import { useMemo, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import { fmtInstant } from '../../api/format';
import type { RbiReturn } from '../../api/types';
import { DueLabel } from '../../components/DueLabel';
import { Badge, Button, Card, DataTable, ErrorState, Loading, SidePanel, Toggle, type Column } from '../../components/ui';
import { useView } from '../../features/profile/useView';
import { RETURNS_KEY, ReturnDueForm } from '../../features/returns/ReturnDueForm';
import { checkedByText } from '../../features/returns/dueForm';
import { returnDueRule, returnSearchText } from '../../features/returns/returns';
import { usePageTitle } from '../../hooks/usePageTitle';

/** "40 without a date" */
export const withoutDateText = (n: number) => `${n.toLocaleString('en-IN')} without a date`;

/** Editors set when each return is due, from the paragraph that says so. Readers see only checked dates. */
export function AdminReturnsPage() {
  usePageTitle('Returns due dates');
  // The same list readers see, for every entity type.
  const q = useQuery({ queryKey: [...RETURNS_KEY, undefined], queryFn: () => api.returns() });
  const docs = useView().data?.documents ?? [];
  const [onlyUnset, setOnlyUnset] = useState(false);
  const [pickedId, setPickedId] = useState<number>();
  const all = q.data?.rows ?? NONE;
  const unset = useMemo(() => all.filter((r) => !r.due), [all]);
  const rows = onlyUnset ? unset : all;
  // Looked up again after each save, so the panel shows the row as stored.
  const picked = all.find((r) => r.id === pickedId);

  const columns = useMemo<Column<RbiReturn>[]>(() => [
    { key: 'name', header: 'Return', narrow: 'title', sortValue: (r) => r.name.toLowerCase(), render: (r) => (
        <div><div className="cell-title">{r.name}</div>{r.code && <div className="cell-sub">{r.code}</div>}</div>) },
    { key: 'frequency', header: "RBI's frequency", width: '150px', render: (r) => r.frequency, sortValue: (r) => r.frequency },
    { key: 'due', header: 'Due', width: '230px', render: (r) => (r.due ? <DueLabel rule={returnDueRule(r.due)} words={r.due.words} /> : <Badge dashed>Not set</Badge>),
      sortValue: (r) => (r.due ? r.due.words : undefined) },
    { key: 'checked', header: 'Checked', width: '170px', render: (r) => <span className="cell-sub">{checkedByText(r.due, fmtInstant)}</span>,
      sortValue: (r) => r.due?.checkedAt },
    { key: 'act', header: '', width: '150px', align: 'right', render: (r) => (
        <Button size="sm" aria-label={`Set due date: ${r.name}`} onClick={() => setPickedId(r.id)}>Set due date</Button>) },
  ], []);

  return (
    <div className="stack">
      {/* The Editors page already has the h1. */}
      <header>
        <h2>Returns due dates</h2>
        <p className="page-sub">Set when each return is due, from the paragraph that says so. Readers see only checked dates.</p>
      </header>
      {q.isLoading ? <Loading /> : q.error ? <ErrorState error={q.error} /> : (
        <Card padded={false}>
          <DataTable rows={rows} columns={columns} rowKey={(r) => String(r.id)} searchText={returnSearchText} searchPlaceholder="Search returns"
                     pageSize={25} toolbar={<Toggle checked={onlyUnset} onChange={setOnlyUnset} label="Only returns without a date" />}
                     notice={<p className="small count-line" aria-live="polite">{withoutDateText(unset.length)}</p>}
                     emptyText={onlyUnset ? 'Every return has a due date.' : 'No returns loaded.'} />
        </Card>
      )}
      <SidePanel open={!!picked} title={picked ? `Set due date: ${picked.name}` : ''} onClose={() => setPickedId(undefined)}>
        {picked && <ReturnDueForm key={picked.id} ret={picked} documents={docs} />}
      </SidePanel>
    </div>
  );
}

const NONE: RbiReturn[] = [];
