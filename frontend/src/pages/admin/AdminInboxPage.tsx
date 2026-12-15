import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi, type InboxRow } from '../../api/admin';
import { fmtDate } from '../../api/format';
import { Badge, Button, Card, DataTable, ErrorState, LinkButton, Loading, Segmented, type Column } from '../../components/ui';

export function AdminInboxPage() {
  const qc = useQueryClient();
  const [status, setStatus] = useState<'NEW' | 'ALL'>('NEW');
  const q = useQuery({ queryKey: ['inbox', status], queryFn: () => adminApi.inbox(status) });
  const refresh = useMutation({ mutationFn: adminApi.refreshInbox, onSuccess: () => qc.invalidateQueries({ queryKey: ['inbox'] }) });
  const ignore = useMutation({ mutationFn: (id: number) => adminApi.setInboxStatus(id, 'IGNORED'), onSuccess: () => qc.invalidateQueries({ queryKey: ['inbox'] }) });

  const columns: Column<InboxRow>[] = [
    { key: 'date', header: 'Published', width: '120px', render: (i) => fmtDate(i.publishedAt), sortValue: (i) => i.publishedAt },
    { key: 'feed', header: 'Feed', width: '150px', render: (i) => <span className="cell-sub">{i.feed}</span>, sortValue: (i) => i.feed },
    { key: 'title', header: 'Title', render: (i) => <span className="cell-title">{i.title}</span> },
    { key: 'status', header: 'Status', width: '100px', render: (i) => <Badge tone={i.status === 'NEW' ? 'blue' : 'neutral'}>{i.status.toLowerCase()}</Badge> },
    { key: 'act', header: '', width: '260px', align: 'right', render: (i) => (
      <div className="cell-actions">
        {i.link && <LinkButton to={i.link} size="sm" variant="ghost" icon="external">RBI</LinkButton>}
        {i.status === 'NEW' && <>
          <Button size="sm" onClick={() => ignore.mutate(i.id)}>Ignore</Button>
          <LinkButton size="sm" variant="primary" icon="plus"
                      to={`/admin/documents/new?inbox=${i.id}&title=${encodeURIComponent(i.title)}${i.link ? `&link=${encodeURIComponent(i.link)}` : ''}`}>Add</LinkButton>
        </>}
      </div>) },
  ];

  return (
    <Card padded={false} title="New on RBI's feeds"
          actions={<>
            <Segmented label="Show" value={status} onChange={setStatus} options={[{ value: 'NEW', label: 'New' }, { value: 'ALL', label: 'All' }]} />
            <Button size="sm" icon="refresh" onClick={() => refresh.mutate()} disabled={refresh.isPending}>{refresh.isPending ? 'Checking' : 'Check now'}</Button>
          </>}>
      {refresh.data && <div className="banner small">{Object.entries(refresh.data).map(([k, v]) => `${k}: ${typeof v === 'number' ? `${v} new` : v}`).join(' · ')}</div>}
      {q.isLoading ? <Loading /> : q.error ? <ErrorState error={q.error} /> : (
        <DataTable rows={q.data!} columns={columns} rowKey={(i) => String(i.id)} initialSort={{ key: 'date', dir: 'desc' }}
                   searchText={(i) => i.title} searchPlaceholder="Search the inbox"
                   emptyText="Nothing new. The feeds are checked every 6 hours, or press Check now." />
      )}
    </Card>
  );
}
