import { useQuery } from '@tanstack/react-query';
import { adminApi, type DocRow } from '../../api/admin';
import { fmtDate } from '../../api/format';
import { TypeBadge } from '../../components/DocBits';
import { Badge, Card, DataTable, ErrorState, LinkButton, Loading, type Column } from '../../components/ui';

export function AdminDocumentsPage() {
  const q = useQuery({ queryKey: ['admin-docs'], queryFn: adminApi.documents });
  const columns: Column<DocRow>[] = [
    { key: 'type', header: 'Type', width: '150px', render: (d) => <TypeBadge type={d.type} />, sortValue: (d) => d.type },
    { key: 'title', narrow: 'title', header: 'Title', render: (d) => <div><div className="cell-title">{d.title}</div><div className="cell-sub">{d.code}</div></div>, sortValue: (d) => d.title },
    { key: 'issued', header: 'Issued', width: '130px', render: (d) => <span className="nowrap">{fmtDate(d.issuedOn)}</span>, sortValue: (d) => d.issuedOn },
    { key: 'pub', header: 'Visible', width: '120px', render: (d) => d.published ? <Badge tone="green">Published</Badge> : <Badge>Hidden</Badge>, sortValue: (d) => (d.published ? 0 : 1) },
    { key: 'edit', header: '', width: '90px', align: 'right', render: (d) => <LinkButton to={`/admin/documents/${d.code}`} size="sm" icon="edit">Edit</LinkButton> },
  ];
  if (q.isLoading) return <Loading />;
  if (q.error) return <ErrorState error={q.error} />;
  return (
    <Card padded={false} title="Documents" actions={<LinkButton to="/admin/documents/new" variant="primary" size="sm" icon="plus">Add document</LinkButton>}>
      <DataTable rows={q.data!} columns={columns} rowKey={(d) => d.code} initialSort={{ key: 'issued', dir: 'desc' }}
                 searchText={(d) => `${d.title} ${d.code}`} searchPlaceholder="Search documents" />
    </Card>
  );
}
