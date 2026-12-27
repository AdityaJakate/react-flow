import { useEffect } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { adminApi, type DocRow } from '../../api/admin';
import { fmtDate } from '../../api/format';
import { TypeBadge } from '../../components/DocBits';
import { Badge, Card, DataTable, ErrorState, LinkButton, Loading, type Column } from '../../components/ui';
import { FOCUS_DOCUMENTS_HEADING } from '../../features/documents/useDeleteDocument';

const CARD_ID = 'admin-documents';

export function AdminDocumentsPage() {
  const q = useQuery({ queryKey: ['admin-docs'], queryFn: adminApi.documents });
  const location = useLocation();
  const navigate = useNavigate();
  const focusHeading = (location.state as { focus?: string } | null)?.focus === FOCUS_DOCUMENTS_HEADING;
  // After a delete the document's page is gone, so focus lands on this list's heading. Once: the state is cleared.
  useEffect(() => {
    if (!focusHeading || !q.data) return;
    const heading = document.querySelector<HTMLElement>(`#${CARD_ID} .card-title`);
    if (heading) { heading.tabIndex = -1; heading.focus(); }
    navigate(`${location.pathname}${location.search}`, { replace: true, state: null });
  }, [focusHeading, q.data, navigate, location.pathname, location.search]);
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
    <Card padded={false} title="Documents" id={CARD_ID} actions={<LinkButton to="/admin/documents/new" variant="primary" size="sm" icon="plus">Add document</LinkButton>}>
      <DataTable rows={q.data!} columns={columns} rowKey={(d) => d.code} initialSort={{ key: 'issued', dir: 'desc' }}
                 searchText={(d) => `${d.title} ${d.code}`} searchPlaceholder="Search documents" />
    </Card>
  );
}
